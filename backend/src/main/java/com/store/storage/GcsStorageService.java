package com.store.storage;

import com.store.config.AppProperties;
import net.coobird.thumbnailator.Thumbnails;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.util.UUID;

@Service
public class GcsStorageService {

    private static final Logger log = LoggerFactory.getLogger(GcsStorageService.class);
    private static final String PUBLIC_CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final GcsObjectClient gcsClient;
    private final CloudinaryStorageClient cloudinaryClient;
    private final MediaValidationService validationService;
    private final AppProperties appProperties;

    public GcsStorageService(GcsObjectClient gcsClient,
                             CloudinaryStorageClient cloudinaryClient,
                             MediaValidationService validationService,
                             AppProperties appProperties) {
        this.gcsClient = gcsClient;
        this.cloudinaryClient = cloudinaryClient;
        this.validationService = validationService;
        this.appProperties = appProperties;
    }

    public StoredMediaResult uploadPublicMedia(MultipartFile file, MediaCategory category, boolean allowVideo) {
        MediaValidationService.ValidatedMedia media = validationService.validate(file, allowVideo);
        String objectKey = buildObjectKey(category, media.originalFilename(), media.extension());

        if (cloudinaryClient.isConfigured()) {
            CloudinaryStorageClient.CloudinaryUploadResult uploaded = cloudinaryClient.upload(
                    objectKey, media.bytes(), media.originalFilename(), media.mimeType(), media.mediaType());
            return new StoredMediaResult(
                    "CLOUDINARY",
                    uploaded.objectKey(),
                    null,
                    uploaded.publicUrl(),
                    uploaded.thumbnailUrl(),
                    media.mediaType(),
                    media.mimeType(),
                    media.originalFilename(),
                    media.fileSize(),
                    media.width(),
                    media.height()
            );
        }

        gcsClient.putObject(objectKey, media.bytes(), media.mimeType(), PUBLIC_CACHE_CONTROL);

        String thumbnailKey = null;
        String thumbnailUrl = null;
        if ("IMAGE".equals(media.mediaType())) {
            byte[] thumbBytes = tryCreateThumbnail(media.bytes(), media.extension());
            if (thumbBytes != null) {
                thumbnailKey = buildThumbnailKey(category, objectKey);
                try {
                    String thumbFormat = "png".equals(media.extension()) ? "image/png" : "image/jpeg";
                    gcsClient.putObject(thumbnailKey, thumbBytes, thumbFormat, PUBLIC_CACHE_CONTROL);
                    thumbnailUrl = buildPublicUrl(thumbnailKey);
                } catch (Exception ex) {
                    log.warn("Thumbnail upload skipped for {}: {}", objectKey, ex.getMessage());
                    thumbnailKey = null;
                }
            }
        }

        String provider = appProperties.getGcs().isConfigured() ? "GCS" : "LOCAL";
        return new StoredMediaResult(
                provider,
                objectKey,
                thumbnailKey,
                buildPublicUrl(objectKey),
                thumbnailUrl,
                media.mediaType(),
                media.mimeType(),
                media.originalFilename(),
                media.fileSize(),
                media.width(),
                media.height()
        );
    }

    public SignedUploadGrant issueSignedUploadUrl(MediaCategory category,
                                                  String originalFilename,
                                                  String contentType,
                                                  long fileSize,
                                                  boolean allowVideo) {
        String mediaType = validationService.validateDeclaredTypeForSignedUpload(
                originalFilename, contentType, fileSize, allowVideo);
        String ext = originalFilename.substring(originalFilename.lastIndexOf('.') + 1).toLowerCase();
        String objectKey = buildObjectKey(category, originalFilename, ext);
        int expiry = appProperties.getGcs().getSignedUrlExpiryMinutes();
        URL signedUrl = gcsClient.createSignedUploadUrl(objectKey, contentType, expiry);
        return new SignedUploadGrant(
                signedUrl.toString(),
                objectKey,
                buildPublicUrl(objectKey),
                mediaType,
                expiry * 60
        );
    }

    public String createSignedPrivateReadUrl(String objectKey) {
        int expiry = appProperties.getGcs().getSignedUrlExpiryMinutes();
        return gcsClient.createSignedReadUrl(objectKey, expiry).toString();
    }

    public void deleteSafely(String objectKey, String thumbnailKey) {
        try {
            if (CloudinaryStorageClient.isCloudinaryKey(objectKey)) {
                cloudinaryClient.delete(objectKey);
                return;
            }
            if (objectKey != null && !objectKey.isBlank()) {
                gcsClient.deleteObject(objectKey);
            }
            if (thumbnailKey != null && !thumbnailKey.isBlank()) {
                gcsClient.deleteObject(thumbnailKey);
            }
        } catch (Exception ex) {
            log.warn("Non-fatal error cleaning up stored media {}: {}", objectKey, ex.getMessage());
        }
    }

    public String buildPublicUrl(String objectKey) {
        String base = appProperties.getGcs().getPublicBaseUrl();
        if (base != null && !base.isBlank()) {
            String trimmed = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
            return trimmed + "/" + objectKey;
        }
        String bucket = appProperties.getGcs().getBucketName();
        if (bucket != null && !bucket.isBlank()) {
            return "https://storage.googleapis.com/" + bucket + "/" + objectKey;
        }
        String backend = appProperties.getBackendUrl();
        String trimmedBackend = backend.endsWith("/") ? backend.substring(0, backend.length() - 1) : backend;
        return trimmedBackend + "/api/v1/media/local/" + objectKey;
    }

    private String buildObjectKey(MediaCategory category, String originalFilename, String ext) {
        String baseName = originalFilename.replaceAll("\\.[^.]+$", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        if (baseName.isBlank()) {
            baseName = "asset";
        }
        if (baseName.length() > 40) {
            baseName = baseName.substring(0, 40);
        }
        return category.getPrefix() + "/" + UUID.randomUUID() + "-" + baseName + "." + ext;
    }

    private String buildThumbnailKey(MediaCategory category, String originalObjectKey) {
        String filePart = originalObjectKey.substring(originalObjectKey.lastIndexOf('/') + 1);
        String stem = filePart.replaceAll("\\.[^.]+$", "");
        String ext = filePart.endsWith(".png") ? "png" : "jpg";
        return category.getPrefix() + "/thumbs/" + stem + "-thumb." + ext;
    }

    private byte[] tryCreateThumbnail(byte[] originalBytes, String ext) {
        if ("avif".equals(ext) || "webp".equals(ext)) {
            return null;
        }
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(originalBytes));
            if (src == null) {
                return null;
            }
            String outFormat = "png".equals(ext) ? "png" : "jpg";
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Thumbnails.of(src)
                    .size(480, 480)
                    .keepAspectRatio(true)
                    .outputQuality(0.85)
                    .outputFormat(outFormat)
                    .toOutputStream(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.debug("Thumbnail creation skipped: {}", ex.getMessage());
            return null;
        }
    }

    public record StoredMediaResult(
            String storageProvider,
            String objectKey,
            String thumbnailKey,
            String publicUrl,
            String thumbnailUrl,
            String mediaType,
            String mimeType,
            String originalFilename,
            long fileSize,
            Integer width,
            Integer height
    ) {}

    public record SignedUploadGrant(
            String uploadUrl,
            String objectKey,
            String publicUrl,
            String mediaType,
            int expiresInSeconds
    ) {}
}
