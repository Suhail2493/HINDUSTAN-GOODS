package com.store.storage;

import org.junit.jupiter.api.Test;

import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

class CloudinaryStorageClientTest {

    @Test
    void buildsPublicIdWithoutExtensionAndParsesKey() {
        String publicId = CloudinaryStorageClient.buildPublicId("hindustan-goods", "products/abc-123-soap.jpg");
        assertThat(publicId).isEqualTo("hindustan-goods/products/abc-123-soap");

        String storedKey = CloudinaryStorageClient.KEY_PREFIX + "image:" + publicId;
        assertThat(CloudinaryStorageClient.isCloudinaryKey(storedKey)).isTrue();
        assertThat(CloudinaryStorageClient.isCloudinaryKey("products/abc-123-soap.jpg")).isFalse();

        CloudinaryStorageClient.ParsedKey parsed = CloudinaryStorageClient.parseKey(storedKey);
        assertThat(parsed).isNotNull();
        assertThat(parsed.resourceType()).isEqualTo("image");
        assertThat(parsed.publicId()).isEqualTo(publicId);
    }

    @Test
    void buildsTransformedThumbnailUrlForCloudinaryImages() {
        String secureUrl = "https://res.cloudinary.com/demo/image/upload/v1700000000/hindustan-goods/products/soap.jpg";
        assertThat(CloudinaryStorageClient.buildThumbnailUrl(secureUrl))
                .isEqualTo("https://res.cloudinary.com/demo/image/upload/c_limit,w_480,h_480,q_auto,f_auto/v1700000000/hindustan-goods/products/soap.jpg");
    }

    @Test
    void computesExpectedSha1Signature() {
        TreeMap<String, String> params = new TreeMap<>();
        params.put("public_id", "sample_image");
        params.put("timestamp", "1315060510");
        // Known Cloudinary documentation test vector: SHA-1("public_id=sample_image&timestamp=1315060510abcd")
        String sig = CloudinaryStorageClient.computeSignature(params, "abcd");
        assertThat(sig).isEqualTo("b4ad47fb4e25c7bf5f92a20089f9db59bc302313");
    }
}
