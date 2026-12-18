package com.store.storage;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.cloud.storage.*;
import com.store.config.AppProperties;
import com.store.exception.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
public class GoogleCloudStorageClient implements GcsObjectClient {

    private static final Logger log = LoggerFactory.getLogger(GoogleCloudStorageClient.class);
    public static final Path LOCAL_MEDIA_ROOT = Path.of("local-media").toAbsolutePath().normalize();

    private final AppProperties appProperties;
    private final Environment environment;
    private volatile Storage storageClient;

    public GoogleCloudStorageClient(AppProperties appProperties, Environment environment) {
        this.appProperties = appProperties;
        this.environment = environment;
    }

    private boolean useLocalFallback() {
        return !appProperties.getGcs().isConfigured()
                && !environment.acceptsProfiles(Profiles.of("prod"));
    }

    public static Path resolveSafeLocalPath(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            throw new StorageException("Media key must not be empty");
        }
        String normalizedKey = objectKey.replace('\\', '/').replaceAll("^/+", "");
        Path target = LOCAL_MEDIA_ROOT.resolve(normalizedKey).normalize();
        if (!target.startsWith(LOCAL_MEDIA_ROOT)) {
            throw new StorageException("Invalid media path");
        }
        return target;
    }

    @Override
    public void putObject(String objectKey, byte[] content, String contentType, String cacheControl) {
        if (useLocalFallback()) {
            try {
                Path target = resolveSafeLocalPath(objectKey);
                Files.createDirectories(target.getParent());
                Files.write(target, content);
                log.debug("Stored local preview media at {}", target);
                return;
            } catch (IOException ex) {
                throw new StorageException("Failed to store media object locally", ex);
            }
        }
        Storage storage = getStorage();
        String bucket = requireBucket();
        try {
            BlobId blobId = BlobId.of(bucket, objectKey);
            BlobInfo blobInfo = BlobInfo.newBuilder(blobId)
                    .setContentType(contentType)
                    .setCacheControl(cacheControl)
                    .build();
            storage.create(blobInfo, content);
            log.debug("Uploaded GCS object gs://{}/{}", bucket, objectKey);
        } catch (Exception ex) {
            log.error("Failed uploading GCS object gs://{}/{}: {}", bucket, objectKey, ex.getMessage());
            throw new StorageException("Failed to store media object in Google Cloud Storage", ex);
        }
    }

    @Override
    public boolean deleteObject(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) {
            return false;
        }
        if (useLocalFallback()) {
            try {
                return Files.deleteIfExists(resolveSafeLocalPath(objectKey));
            } catch (IOException ex) {
                log.warn("Failed deleting local preview media {}: {}", objectKey, ex.getMessage());
                return false;
            }
        }
        Storage storage = getStorage();
        String bucket = requireBucket();
        try {
            boolean deleted = storage.delete(BlobId.of(bucket, objectKey));
            log.debug("Delete GCS object gs://{}/{} -> {}", bucket, objectKey, deleted);
            return deleted;
        } catch (Exception ex) {
            log.error("Failed deleting GCS object gs://{}/{}: {}", bucket, objectKey, ex.getMessage());
            throw new StorageException("Failed to delete media object from Google Cloud Storage", ex);
        }
    }

    @Override
    public URL createSignedUploadUrl(String objectKey, String contentType, int expiryMinutes) {
        Storage storage = getStorage();
        String bucket = requireBucket();
        try {
            BlobInfo blobInfo = BlobInfo.newBuilder(BlobId.of(bucket, objectKey))
                    .setContentType(contentType)
                    .build();
            return storage.signUrl(
                    blobInfo,
                    expiryMinutes,
                    TimeUnit.MINUTES,
                    Storage.SignUrlOption.httpMethod(HttpMethod.PUT),
                    Storage.SignUrlOption.withExtHeaders(Map.of("Content-Type", contentType)),
                    Storage.SignUrlOption.withV4Signature()
            );
        } catch (Exception ex) {
            log.error("Failed generating signed upload URL for {}: {}", objectKey, ex.getMessage());
            throw new StorageException("Failed to generate GCS signed upload URL", ex);
        }
    }

    @Override
    public URL createSignedReadUrl(String objectKey, int expiryMinutes) {
        Storage storage = getStorage();
        String bucket = requireBucket();
        try {
            BlobInfo blobInfo = BlobInfo.newBuilder(BlobId.of(bucket, objectKey)).build();
            return storage.signUrl(
                    blobInfo,
                    expiryMinutes,
                    TimeUnit.MINUTES,
                    Storage.SignUrlOption.httpMethod(HttpMethod.GET),
                    Storage.SignUrlOption.withV4Signature()
            );
        } catch (Exception ex) {
            log.error("Failed generating signed read URL for {}: {}", objectKey, ex.getMessage());
            throw new StorageException("Failed to generate GCS signed read URL", ex);
        }
    }

    private Storage getStorage() {
        if (storageClient != null) {
            return storageClient;
        }
        synchronized (this) {
            if (storageClient != null) {
                return storageClient;
            }
            if (!appProperties.getGcs().isConfigured()) {
                throw new StorageException("Google Cloud Storage is not configured. Set GCS_BUCKET_NAME and credentials.");
            }
            try {
                StorageOptions.Builder builder = StorageOptions.newBuilder();
                String projectId = appProperties.getGcs().getProjectId();
                if (projectId != null && !projectId.isBlank()) {
                    builder.setProjectId(projectId);
                }

                String rawCreds = appProperties.getGcs().getCredentialsJson();
                if (rawCreds != null && !rawCreds.isBlank()) {
                    byte[] jsonBytes = decodeCredentialsBytes(rawCreds.trim());
                    GoogleCredentials credentials = ServiceAccountCredentials
                            .fromStream(new ByteArrayInputStream(jsonBytes));
                    builder.setCredentials(credentials);
                }
                storageClient = builder.build().getService();
                return storageClient;
            } catch (IOException ex) {
                throw new StorageException("Invalid GCS service account credentials configuration", ex);
            }
        }
    }

    private byte[] decodeCredentialsBytes(String value) {
        if (value.startsWith("{")) {
            return value.getBytes(StandardCharsets.UTF_8);
        }
        return Base64.getDecoder().decode(value);
    }

    private String requireBucket() {
        String bucket = appProperties.getGcs().getBucketName();
        if (bucket == null || bucket.isBlank()) {
            throw new StorageException("GCS_BUCKET_NAME is not configured");
        }
        return bucket;
    }
}
