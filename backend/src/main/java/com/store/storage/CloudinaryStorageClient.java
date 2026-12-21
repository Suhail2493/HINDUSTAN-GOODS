package com.store.storage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.store.config.AppProperties;
import com.store.exception.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

@Component
public class CloudinaryStorageClient {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryStorageClient.class);
    public static final String KEY_PREFIX = "cloudinary:";

    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public CloudinaryStorageClient(AppProperties appProperties, ObjectMapper objectMapper) {
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public boolean isConfigured() {
        return appProperties.getCloudinary().isConfigured();
    }

    public static boolean isCloudinaryKey(String objectKey) {
        return objectKey != null && objectKey.startsWith(KEY_PREFIX);
    }

    public CloudinaryUploadResult upload(String rawObjectKey,
                                         byte[] content,
                                         String originalFilename,
                                         String contentType,
                                         String mediaType) {
        AppProperties.Cloudinary cfg = appProperties.getCloudinary();
        if (!cfg.isConfigured()) {
            throw new StorageException("Cloudinary is not configured. Set CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, and CLOUDINARY_API_SECRET.");
        }

        String resourceType = "VIDEO".equalsIgnoreCase(mediaType) ? "video" : "image";
        String publicId = buildPublicId(cfg.getFolder(), rawObjectKey);
        String timestamp = String.valueOf(Instant.now().getEpochSecond());

        TreeMap<String, String> signedParams = new TreeMap<>();
        signedParams.put("overwrite", "true");
        signedParams.put("public_id", publicId);
        signedParams.put("timestamp", timestamp);
        String signature = computeSignature(signedParams, cfg.getApiSecret().trim());

        String boundary = "----HGCloudinary" + UUID.randomUUID().toString().replace("-", "");
        byte[] multipartBody = buildMultipartBody(
                boundary,
                Map.of(
                        "api_key", cfg.getApiKey().trim(),
                        "timestamp", timestamp,
                        "public_id", publicId,
                        "overwrite", "true",
                        "signature", signature
                ),
                originalFilename != null && !originalFilename.isBlank() ? originalFilename : "upload",
                contentType != null && !contentType.isBlank() ? contentType : "application/octet-stream",
                content
        );

        String endpoint = "https://api.cloudinary.com/v1_1/" + cfg.getCloudName().trim()
                + "/" + resourceType + "/upload";
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(120))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(multipartBody))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Cloudinary upload failed (status={}): {}", response.statusCode(), response.body());
                throw new StorageException("Cloudinary upload failed (HTTP " + response.statusCode() + ")");
            }
            JsonNode json = objectMapper.readTree(response.body());
            String secureUrl = json.path("secure_url").asText("");
            String returnedPublicId = json.path("public_id").asText(publicId);
            if (secureUrl.isBlank()) {
                throw new StorageException("Cloudinary response missing secure_url");
            }
            String storedKey = KEY_PREFIX + resourceType + ":" + returnedPublicId;
            String thumbnailUrl = "image".equals(resourceType) ? buildThumbnailUrl(secureUrl) : null;
            log.debug("Uploaded Cloudinary asset {} -> {}", storedKey, secureUrl);
            return new CloudinaryUploadResult(storedKey, secureUrl, thumbnailUrl);
        } catch (StorageException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new StorageException("Cloudinary upload interrupted", ex);
        } catch (Exception ex) {
            log.error("Cloudinary upload error: {}", ex.getMessage());
            throw new StorageException("Failed to store media object in Cloudinary", ex);
        }
    }

    public boolean delete(String storedObjectKey) {
        if (!isCloudinaryKey(storedObjectKey)) {
            return false;
        }
        AppProperties.Cloudinary cfg = appProperties.getCloudinary();
        if (!cfg.isConfigured()) {
            return false;
        }
        ParsedKey parsed = parseKey(storedObjectKey);
        if (parsed == null) {
            return false;
        }

        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        TreeMap<String, String> signedParams = new TreeMap<>();
        signedParams.put("public_id", parsed.publicId());
        signedParams.put("timestamp", timestamp);
        String signature = computeSignature(signedParams, cfg.getApiSecret().trim());

        String form = "public_id=" + urlEncode(parsed.publicId())
                + "&timestamp=" + urlEncode(timestamp)
                + "&api_key=" + urlEncode(cfg.getApiKey().trim())
                + "&signature=" + urlEncode(signature);

        String endpoint = "https://api.cloudinary.com/v1_1/" + cfg.getCloudName().trim()
                + "/" + parsed.resourceType() + "/destroy";
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            boolean ok = response.statusCode() >= 200 && response.statusCode() < 300;
            if (!ok) {
                log.warn("Cloudinary delete failed for {} (status={}): {}", storedObjectKey, response.statusCode(), response.body());
            }
            return ok;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ex) {
            log.warn("Cloudinary delete error for {}: {}", storedObjectKey, ex.getMessage());
            return false;
        }
    }

    static String buildPublicId(String folder, String rawObjectKey) {
        String withoutExt = rawObjectKey.replaceAll("\\.[^./]+$", "").replaceAll("^/+", "");
        String cleanFolder = folder == null ? "" : folder.trim().replaceAll("^/+|/+$", "");
        return cleanFolder.isEmpty() ? withoutExt : cleanFolder + "/" + withoutExt;
    }

    static String buildThumbnailUrl(String secureUrl) {
        if (secureUrl == null || !secureUrl.contains("/upload/")) {
            return secureUrl;
        }
        return secureUrl.replaceFirst("/upload/", "/upload/c_limit,w_480,h_480,q_auto,f_auto/");
    }

    static ParsedKey parseKey(String storedKey) {
        if (!isCloudinaryKey(storedKey)) {
            return null;
        }
        String rest = storedKey.substring(KEY_PREFIX.length());
        int sep = rest.indexOf(':');
        if (sep <= 0 || sep >= rest.length() - 1) {
            return null;
        }
        return new ParsedKey(rest.substring(0, sep), rest.substring(sep + 1));
    }

    static String computeSignature(TreeMap<String, String> sortedParams, String apiSecret) {
        StringBuilder toSign = new StringBuilder();
        for (Map.Entry<String, String> e : sortedParams.entrySet()) {
            if (e.getValue() == null || e.getValue().isBlank()) {
                continue;
            }
            if (!toSign.isEmpty()) {
                toSign.append('&');
            }
            toSign.append(e.getKey()).append('=').append(e.getValue());
        }
        toSign.append(apiSecret);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(md.digest(toSign.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-1 unavailable", ex);
        }
    }

    private byte[] buildMultipartBody(String boundary,
                                      Map<String, String> fields,
                                      String filename,
                                      String contentType,
                                      byte[] fileBytes) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            String safeFilename = filename.replace("\"", "_").replace("\r", "").replace("\n", "");
            for (Map.Entry<String, String> e : fields.entrySet()) {
                out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
                out.write(("Content-Disposition: form-data; name=\"" + e.getKey() + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                out.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
            out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + safeFilename + "\"\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(fileBytes);
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            return out.toByteArray();
        } catch (IOException ex) {
            throw new StorageException("Failed preparing upload request", ex);
        }
    }

    private String urlEncode(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }

    public record ParsedKey(String resourceType, String publicId) {}

    public record CloudinaryUploadResult(String objectKey, String publicUrl, String thumbnailUrl) {}
}
