package com.store.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String frontendUrl = "http://localhost:3000";
    private String backendUrl = "http://localhost:8080";
    private final Jwt jwt = new Jwt();
    private final Mail mail = new Mail();
    private final Razorpay razorpay = new Razorpay();
    private final Gcs gcs = new Gcs();
    private final Cloudinary cloudinary = new Cloudinary();
    private final AdminBootstrap adminBootstrap = new AdminBootstrap();
    private final Inventory inventory = new Inventory();

    public String getFrontendUrl() {
        return frontendUrl;
    }

    public void setFrontendUrl(String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    public String getBackendUrl() {
        return backendUrl;
    }

    public void setBackendUrl(String backendUrl) {
        this.backendUrl = backendUrl;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public Mail getMail() {
        return mail;
    }

    public Razorpay getRazorpay() {
        return razorpay;
    }

    public Gcs getGcs() {
        return gcs;
    }

    public Cloudinary getCloudinary() {
        return cloudinary;
    }

    public AdminBootstrap getAdminBootstrap() {
        return adminBootstrap;
    }

    public Inventory getInventory() {
        return inventory;
    }

    public static class Jwt {
        private String secret;
        private long accessExpirationMs = 900_000L;
        private long refreshExpirationMs = 604_800_000L;

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public long getAccessExpirationMs() {
            return accessExpirationMs;
        }

        public void setAccessExpirationMs(long accessExpirationMs) {
            this.accessExpirationMs = accessExpirationMs;
        }

        public long getRefreshExpirationMs() {
            return refreshExpirationMs;
        }

        public void setRefreshExpirationMs(long refreshExpirationMs) {
            this.refreshExpirationMs = refreshExpirationMs;
        }
    }

    public static class Mail {
        private String from = "noreply@hindustangoods.com";
        private String senderName = "Hindustan Goods";
        private boolean enabled = false;
        private String brevoApiKey = "";
        private String resendApiKey = "";
        private String resendFrom = "";

        public String getFrom() {
            return from;
        }

        public void setFrom(String from) {
            this.from = from;
        }

        public String getSenderName() {
            return senderName;
        }

        public void setSenderName(String senderName) {
            this.senderName = senderName;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getBrevoApiKey() {
            return brevoApiKey;
        }

        public void setBrevoApiKey(String brevoApiKey) {
            this.brevoApiKey = brevoApiKey;
        }

        public String getResendApiKey() {
            return resendApiKey;
        }

        public void setResendApiKey(String resendApiKey) {
            this.resendApiKey = resendApiKey;
        }

        public String getResendFrom() {
            return resendFrom;
        }

        public void setResendFrom(String resendFrom) {
            this.resendFrom = resendFrom;
        }
    }

    public static class Razorpay {
        private String keyId = "";
        private String keySecret = "";
        private String webhookSecret = "";

        public String getKeyId() {
            return keyId;
        }

        public void setKeyId(String keyId) {
            this.keyId = keyId;
        }

        public String getKeySecret() {
            return keySecret;
        }

        public void setKeySecret(String keySecret) {
            this.keySecret = keySecret;
        }

        public String getWebhookSecret() {
            return webhookSecret;
        }

        public void setWebhookSecret(String webhookSecret) {
            this.webhookSecret = webhookSecret;
        }

        public boolean isConfigured() {
            return keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank();
        }
    }

    public static class Gcs {
        private String projectId = "";
        private String bucketName = "";
        private String publicBaseUrl = "";
        private String credentialsJson = "";
        private int signedUrlExpiryMinutes = 15;
        private long maxImageSizeBytes = 10L * 1024 * 1024;
        private long maxVideoSizeBytes = 100L * 1024 * 1024;
        private int maxFilesPerUpload = 20;

        public String getProjectId() {
            return projectId;
        }

        public void setProjectId(String projectId) {
            this.projectId = projectId;
        }

        public String getBucketName() {
            return bucketName;
        }

        public void setBucketName(String bucketName) {
            this.bucketName = bucketName;
        }

        public String getPublicBaseUrl() {
            return publicBaseUrl;
        }

        public void setPublicBaseUrl(String publicBaseUrl) {
            this.publicBaseUrl = publicBaseUrl;
        }

        public String getCredentialsJson() {
            return credentialsJson;
        }

        public void setCredentialsJson(String credentialsJson) {
            this.credentialsJson = credentialsJson;
        }

        public int getSignedUrlExpiryMinutes() {
            return signedUrlExpiryMinutes;
        }

        public void setSignedUrlExpiryMinutes(int signedUrlExpiryMinutes) {
            this.signedUrlExpiryMinutes = signedUrlExpiryMinutes;
        }

        public long getMaxImageSizeBytes() {
            return maxImageSizeBytes;
        }

        public void setMaxImageSizeBytes(long maxImageSizeBytes) {
            this.maxImageSizeBytes = maxImageSizeBytes;
        }

        public long getMaxVideoSizeBytes() {
            return maxVideoSizeBytes;
        }

        public void setMaxVideoSizeBytes(long maxVideoSizeBytes) {
            this.maxVideoSizeBytes = maxVideoSizeBytes;
        }

        public int getMaxFilesPerUpload() {
            return maxFilesPerUpload;
        }

        public void setMaxFilesPerUpload(int maxFilesPerUpload) {
            this.maxFilesPerUpload = maxFilesPerUpload;
        }

        public boolean isConfigured() {
            return bucketName != null && !bucketName.isBlank();
        }
    }

    public static class Cloudinary {
        private String cloudName = "";
        private String apiKey = "";
        private String apiSecret = "";
        private String folder = "hindustan-goods";

        public String getCloudName() {
            return cloudName;
        }

        public void setCloudName(String cloudName) {
            this.cloudName = cloudName;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getApiSecret() {
            return apiSecret;
        }

        public void setApiSecret(String apiSecret) {
            this.apiSecret = apiSecret;
        }

        public String getFolder() {
            return folder;
        }

        public void setFolder(String folder) {
            this.folder = folder;
        }

        public boolean isConfigured() {
            return cloudName != null && !cloudName.isBlank()
                    && apiKey != null && !apiKey.isBlank()
                    && apiSecret != null && !apiSecret.isBlank();
        }
    }

    public static class AdminBootstrap {
        private String email = "";
        private String password = "";

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class Inventory {
        private int reservationTimeoutMinutes = 20;

        public int getReservationTimeoutMinutes() {
            return reservationTimeoutMinutes;
        }

        public void setReservationTimeoutMinutes(int reservationTimeoutMinutes) {
            this.reservationTimeoutMinutes = reservationTimeoutMinutes;
        }
    }
}
