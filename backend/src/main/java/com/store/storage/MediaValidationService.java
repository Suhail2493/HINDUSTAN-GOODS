package com.store.storage;

import com.store.config.AppProperties;
import com.store.exception.BadRequestException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class MediaValidationService {

    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "avif");
    private static final Set<String> VIDEO_EXTENSIONS = Set.of("mp4", "webm");

    private static final Map<String, Set<String>> EXTENSION_TO_MIME = Map.of(
            "jpg", Set.of("image/jpeg", "image/jpg"),
            "jpeg", Set.of("image/jpeg", "image/jpg"),
            "png", Set.of("image/png"),
            "webp", Set.of("image/webp"),
            "avif", Set.of("image/avif"),
            "mp4", Set.of("video/mp4"),
            "webm", Set.of("video/webm")
    );

    private final AppProperties appProperties;

    public MediaValidationService(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public ValidatedMedia validate(MultipartFile file, boolean allowVideo) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file must not be empty");
        }

        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload";
        String ext = extractExtension(originalName);

        boolean isImage = IMAGE_EXTENSIONS.contains(ext);
        boolean isVideo = VIDEO_EXTENSIONS.contains(ext);

        if (!isImage && !(allowVideo && isVideo)) {
            throw new BadRequestException(allowVideo
                    ? "Unsupported media type. Allowed images: JPG, JPEG, PNG, WebP, AVIF. Allowed videos: MP4, WebM."
                    : "Unsupported image type. Allowed images: JPG, JPEG, PNG, WebP, AVIF.");
        }

        long maxSize = isImage
                ? appProperties.getGcs().getMaxImageSizeBytes()
                : appProperties.getGcs().getMaxVideoSizeBytes();
        if (file.getSize() > maxSize) {
            throw new BadRequestException("File '" + originalName + "' exceeds maximum allowed size of "
                    + (maxSize / (1024 * 1024)) + " MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Unable to read uploaded file bytes");
        }

        String detectedMime = detectMimeByMagicBytes(bytes, ext);
        if (detectedMime == null) {
            throw new BadRequestException("File content does not match a valid supported media signature");
        }

        String declaredMime = file.getContentType() != null
                ? file.getContentType().toLowerCase(Locale.ROOT).split(";")[0].trim()
                : detectedMime;
        Set<String> expectedMimes = EXTENSION_TO_MIME.getOrDefault(ext, Set.of());
        if (!expectedMimes.contains(detectedMime)
                || (!declaredMime.isBlank() && !declaredMime.equals("application/octet-stream")
                    && !expectedMimes.contains(declaredMime))) {
            throw new BadRequestException("File extension and MIME content mismatch for '" + originalName + "'");
        }

        Integer width = null;
        Integer height = null;
        if (isImage) {
            int[] dims = readImageDimensions(bytes);
            if (dims != null) {
                width = dims[0];
                height = dims[1];
            }
        }

        return new ValidatedMedia(
                originalName,
                ext,
                isImage ? "IMAGE" : "VIDEO",
                detectedMime,
                bytes,
                bytes.length,
                width,
                height
        );
    }

    public String validateDeclaredTypeForSignedUpload(String filename, String contentType, long fileSize, boolean allowVideo) {
        String ext = extractExtension(filename);
        boolean isImage = IMAGE_EXTENSIONS.contains(ext);
        boolean isVideo = VIDEO_EXTENSIONS.contains(ext);
        if (!isImage && !(allowVideo && isVideo)) {
            throw new BadRequestException("Unsupported media extension: " + ext);
        }
        long maxSize = isImage
                ? appProperties.getGcs().getMaxImageSizeBytes()
                : appProperties.getGcs().getMaxVideoSizeBytes();
        if (fileSize <= 0 || fileSize > maxSize) {
            throw new BadRequestException("File size exceeds limit");
        }
        String normalizedMime = contentType != null ? contentType.toLowerCase(Locale.ROOT).trim() : "";
        if (!EXTENSION_TO_MIME.getOrDefault(ext, Set.of()).contains(normalizedMime)) {
            throw new BadRequestException("Content type does not match extension");
        }
        return isImage ? "IMAGE" : "VIDEO";
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            throw new BadRequestException("File must have a valid extension");
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private String detectMimeByMagicBytes(byte[] b, String ext) {
        if (b.length < 12) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return "image/png";
        }
        // WebP: RIFF....WEBP
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        // ISO BMFF (AVIF or MP4): ....ftyp....
        if (b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
            String brand = new String(b, 8, Math.min(8, b.length - 8), StandardCharsets.US_ASCII);
            if (brand.startsWith("avif") || brand.startsWith("avis") || "avif".equals(ext)) {
                return "image/avif";
            }
            return "video/mp4";
        }
        // WebM / EBML: 1A 45 DF A3
        if ((b[0] & 0xFF) == 0x1A && (b[1] & 0xFF) == 0x45 && (b[2] & 0xFF) == 0xDF && (b[3] & 0xFF) == 0xA3) {
            return "video/webm";
        }
        return null;
    }

    private int[] readImageDimensions(byte[] bytes) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img != null) {
                return new int[]{img.getWidth(), img.getHeight()};
            }
        } catch (IOException ignored) {
        }
        return null;
    }

    public record ValidatedMedia(
            String originalFilename,
            String extension,
            String mediaType,
            String mimeType,
            byte[] bytes,
            long fileSize,
            Integer width,
            Integer height
    ) {}
}
