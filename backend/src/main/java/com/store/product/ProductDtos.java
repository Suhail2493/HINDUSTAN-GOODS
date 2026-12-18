package com.store.product;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record ProductMediaDto(
            Long id,
            Long productId,
            Long variantId,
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
            Integer height,
            String altText,
            int displayOrder,
            boolean isPrimary,
            Instant createdAt
    ) {}

    public record ProductVariantDto(
            Long id,
            Long productId,
            String sku,
            String variantName,
            String color,
            String size,
            String modelOption,
            BigDecimal regularPrice,
            BigDecimal effectivePrice,
            BigDecimal priceOverride,
            BigDecimal discountedPriceOverride,
            int stockQuantity,
            boolean active,
            List<ProductMediaDto> media
    ) {}

    public record ProductSummaryDto(
            Long id,
            String name,
            String slug,
            String sku,
            String brand,
            Long categoryId,
            String categoryName,
            String categorySlug,
            BigDecimal regularPrice,
            BigDecimal discountedPrice,
            BigDecimal effectivePrice,
            int discountPercentage,
            BigDecimal averageRating,
            int reviewCount,
            int totalSold,
            int stockQuantity,
            boolean inStock,
            boolean isFeatured,
            boolean isBestseller,
            boolean isTrending,
            boolean isNewArrival,
            boolean published,
            String primaryImageUrl,
            String primaryThumbnailUrl
    ) {}

    public record ProductDetailDto(
            Long id,
            String name,
            String slug,
            String sku,
            String brand,
            Long categoryId,
            String categoryName,
            String categorySlug,
            String shortDescription,
            String description,
            String specificationsJson,
            BigDecimal regularPrice,
            BigDecimal discountedPrice,
            BigDecimal effectivePrice,
            int discountPercentage,
            BigDecimal taxRate,
            Integer weightGrams,
            BigDecimal averageRating,
            int reviewCount,
            int totalSold,
            int stockQuantity,
            boolean inStock,
            boolean isFeatured,
            boolean isBestseller,
            boolean isTrending,
            boolean isNewArrival,
            boolean published,
            String metaTitle,
            String metaDescription,
            String metaKeywords,
            List<ProductMediaDto> media,
            List<ProductVariantDto> variants,
            List<ProductSummaryDto> relatedProducts,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record VariantRequest(
            Long id,
            @NotBlank @Size(max = 100) String sku,
            @NotBlank @Size(max = 150) String variantName,
            @Size(max = 60) String color,
            @Size(max = 60) String size,
            @Size(max = 80) String modelOption,
            @DecimalMin("0.01") BigDecimal priceOverride,
            @DecimalMin("0.01") BigDecimal discountedPriceOverride,
            @Min(0) Integer initialStock,
            @Min(0) Integer lowStockThreshold,
            Boolean active
    ) {}

    public record ProductRequest(
            @NotNull Long categoryId,
            @NotBlank @Size(max = 220) String name,
            @Size(max = 250) String slug,
            @NotBlank @Size(max = 100) String sku,
            @Size(max = 120) String brand,
            @Size(max = 500) String shortDescription,
            String description,
            String specificationsJson,
            @NotNull @DecimalMin("0.01") BigDecimal regularPrice,
            @DecimalMin("0.01") BigDecimal discountedPrice,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal taxRate,
            @Min(0) Integer weightGrams,
            @Min(0) Integer initialStock,
            @Min(0) Integer lowStockThreshold,
            Boolean isFeatured,
            Boolean isBestseller,
            Boolean isTrending,
            Boolean isNewArrival,
            Boolean published,
            @Size(max = 180) String metaTitle,
            @Size(max = 320) String metaDescription,
            @Size(max = 320) String metaKeywords,
            @Valid List<VariantRequest> variants
    ) {}

    public record ReorderMediaRequest(
            @NotEmpty List<Long> mediaIds
    ) {}

    public record SignedMediaUploadRequest(
            @NotBlank String filename,
            @NotBlank String contentType,
            @Positive long fileSize,
            Long variantId
    ) {}

    public record ConfirmSignedMediaRequest(
            @NotBlank String objectKey,
            @NotBlank String originalFilename,
            @NotBlank String mimeType,
            @Positive long fileSize,
            Long variantId,
            Integer width,
            Integer height,
            String altText,
            Boolean isPrimary
    ) {}

    public record SearchSuggestionsDto(
            List<ProductSummaryDto> products,
            List<String> brands
    ) {}
}
