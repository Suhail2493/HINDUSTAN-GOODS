package com.store.storage;

import java.net.URL;

public interface GcsObjectClient {

    void putObject(String objectKey, byte[] content, String contentType, String cacheControl);

    boolean deleteObject(String objectKey);

    URL createSignedUploadUrl(String objectKey, String contentType, int expiryMinutes);

    URL createSignedReadUrl(String objectKey, int expiryMinutes);
}
