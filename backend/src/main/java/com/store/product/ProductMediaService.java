package com.store.product;

import com.store.audit.AuditLogService;
import com.store.config.AppProperties;
import com.store.exception.BadRequestException;
import com.store.exception.ResourceNotFoundException;
import com.store.storage.GcsStorageService;
import com.store.storage.MediaCategory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@Service
public class ProductMediaService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductMediaRepository mediaRepository;
    private final GcsStorageService gcsStorageService;
    private final AppProperties appProperties;
    private final AuditLogService auditLogService;

    public ProductMediaService(ProductRepository productRepository,
                               ProductVariantRepository variantRepository,
                               ProductMediaRepository mediaRepository,
                               GcsStorageService gcsStorageService,
                               AppProperties appProperties,
                               AuditLogService auditLogService) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.mediaRepository = mediaRepository;
        this.gcsStorageService = gcsStorageService;
        this.appProperties = appProperties;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<ProductDtos.ProductMediaDto> listMedia(Long productId, Long variantId) {
        List<ProductMedia> list = variantId != null
                ? mediaRepository.findByProductIdAndVariantIdOrderByDisplayOrderAscIdAsc(productId, variantId)
                : mediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId);
        return list.stream().map(ProductMediaService::toDto).toList();
    }

    @Transactional
    public ProductDtos.ProductMediaDto uploadSingle(Long productId,
                                                    MultipartFile file,
                                                    Long variantId,
                                                    String altText,
                                                    Boolean isPrimary) {
        Product product = findProduct(productId);
        ProductVariant variant = resolveVariant(productId, variantId);
        MediaCategory category = variant != null ? MediaCategory.VARIANTS : MediaCategory.PRODUCTS;

        GcsStorageService.StoredMediaResult stored = gcsStorageService.uploadPublicMedia(file, category, true);
        try {
            int nextOrder = mediaRepository.findMaxDisplayOrder(productId) + 1;
            boolean hasPrimary = mediaRepository.findFirstByProductIdAndIsPrimaryTrue(productId).isPresent();
            boolean makePrimary = Boolean.TRUE.equals(isPrimary) || (!hasPrimary && "IMAGE".equals(stored.mediaType()));

            if (makePrimary) {
                mediaRepository.clearPrimaryForProduct(productId);
            }

            ProductMedia entity = new ProductMedia();
            entity.setProduct(product);
            entity.setVariant(variant);
            entity.setStorageProvider(stored.storageProvider());
            entity.setObjectKey(stored.objectKey());
            entity.setThumbnailKey(stored.thumbnailKey());
            entity.setPublicUrl(stored.publicUrl());
            entity.setThumbnailUrl(stored.thumbnailUrl());
            entity.setMediaType(stored.mediaType());
            entity.setMimeType(stored.mimeType());
            entity.setOriginalFilename(stored.originalFilename());
            entity.setFileSize(stored.fileSize());
            entity.setWidth(stored.width());
            entity.setHeight(stored.height());
            entity.setAltText(altText != null && !altText.isBlank() ? altText.trim() : product.getName());
            entity.setDisplayOrder(nextOrder);
            entity.setPrimary(makePrimary);

            entity = mediaRepository.save(entity);
            auditLogService.record("PRODUCT_MEDIA_UPLOADED", "ProductMedia", entity.getId().toString(),
                    Map.of("productId", productId, "objectKey", stored.objectKey(), "mediaType", stored.mediaType()));
            return toDto(entity);
        } catch (RuntimeException ex) {
            gcsStorageService.deleteSafely(stored.objectKey(), stored.thumbnailKey());
            throw ex;
        }
    }

    @Transactional
    public List<ProductDtos.ProductMediaDto> uploadBatch(Long productId,
                                                          List<MultipartFile> files,
                                                          Long variantId) {
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("At least one file must be provided");
        }
        int maxFiles = appProperties.getGcs().getMaxFilesPerUpload();
        if (files.size() > maxFiles) {
            throw new BadRequestException("Cannot upload more than " + maxFiles + " files in a single batch");
        }
        List<ProductDtos.ProductMediaDto> results = new ArrayList<>();
        for (MultipartFile file : files) {
            results.add(uploadSingle(productId, file, variantId, null, null));
        }
        return results;
    }

    public GcsStorageService.SignedUploadGrant createSignedUploadUrl(Long productId,
                                                                     ProductDtos.SignedMediaUploadRequest request) {
        findProduct(productId);
        ProductVariant variant = resolveVariant(productId, request.variantId());
        MediaCategory category = variant != null ? MediaCategory.VARIANTS : MediaCategory.PRODUCTS;
        return gcsStorageService.issueSignedUploadUrl(
                category, request.filename(), request.contentType(), request.fileSize(), true);
    }

    @Transactional
    public ProductDtos.ProductMediaDto confirmSignedUpload(Long productId,
                                                             ProductDtos.ConfirmSignedMediaRequest req) {
        Product product = findProduct(productId);
        ProductVariant variant = resolveVariant(productId, req.variantId());

        int nextOrder = mediaRepository.findMaxDisplayOrder(productId) + 1;
        String mediaType = req.mimeType().startsWith("video/") ? "VIDEO" : "IMAGE";
        boolean hasPrimary = mediaRepository.findFirstByProductIdAndIsPrimaryTrue(productId).isPresent();
        boolean makePrimary = Boolean.TRUE.equals(req.isPrimary()) || (!hasPrimary && "IMAGE".equals(mediaType));

        if (makePrimary) {
            mediaRepository.clearPrimaryForProduct(productId);
        }

        ProductMedia entity = new ProductMedia();
        entity.setProduct(product);
        entity.setVariant(variant);
        entity.setStorageProvider("GCS");
        entity.setObjectKey(req.objectKey());
        entity.setPublicUrl(gcsStorageService.buildPublicUrl(req.objectKey()));
        entity.setMediaType(mediaType);
        entity.setMimeType(req.mimeType());
        entity.setOriginalFilename(req.originalFilename());
        entity.setFileSize(req.fileSize());
        entity.setWidth(req.width());
        entity.setHeight(req.height());
        entity.setAltText(req.altText() != null && !req.altText().isBlank() ? req.altText() : product.getName());
        entity.setDisplayOrder(nextOrder);
        entity.setPrimary(makePrimary);

        entity = mediaRepository.save(entity);
        return toDto(entity);
    }

    @Transactional
    public List<ProductDtos.ProductMediaDto> reorder(Long productId, List<Long> orderedIds) {
        findProduct(productId);
        List<ProductMedia> existing = mediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId);
        if (existing.isEmpty()) {
            return List.of();
        }
        Map<Long, ProductMedia> byId = new HashMap<>();
        for (ProductMedia m : existing) {
            byId.put(m.getId(), m);
        }
        for (Long id : orderedIds) {
            if (!byId.containsKey(id)) {
                throw new BadRequestException("Media item " + id + " does not belong to product " + productId);
            }
        }
        int order = 0;
        Set<Long> seen = new HashSet<>();
        for (Long id : orderedIds) {
            if (seen.add(id)) {
                byId.get(id).setDisplayOrder(order++);
            }
        }
        for (ProductMedia m : existing) {
            if (seen.add(m.getId())) {
                m.setDisplayOrder(order++);
            }
        }
        mediaRepository.saveAll(existing);
        return mediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId)
                .stream().map(ProductMediaService::toDto).toList();
    }

    @Transactional
    public ProductDtos.ProductMediaDto setPrimary(Long productId, Long mediaId) {
        findProduct(productId);
        ProductMedia media = mediaRepository.findByIdAndProductId(mediaId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found"));
        if (!"IMAGE".equals(media.getMediaType())) {
            throw new BadRequestException("Only image items can be set as the primary gallery image");
        }
        mediaRepository.clearPrimaryForProduct(productId);
        media.setPrimary(true);
        media = mediaRepository.save(media);
        return toDto(media);
    }

    @Transactional
    public ProductDtos.ProductMediaDto replaceMedia(Long productId, Long mediaId, MultipartFile file) {
        findProduct(productId);
        ProductMedia existing = mediaRepository.findByIdAndProductId(mediaId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found"));

        MediaCategory category = existing.getVariant() != null ? MediaCategory.VARIANTS : MediaCategory.PRODUCTS;
        GcsStorageService.StoredMediaResult stored = gcsStorageService.uploadPublicMedia(file, category, true);

        String oldObjectKey = existing.getObjectKey();
        String oldThumbKey = existing.getThumbnailKey();

        try {
            existing.setObjectKey(stored.objectKey());
            existing.setThumbnailKey(stored.thumbnailKey());
            existing.setPublicUrl(stored.publicUrl());
            existing.setThumbnailUrl(stored.thumbnailUrl());
            existing.setMediaType(stored.mediaType());
            existing.setMimeType(stored.mimeType());
            existing.setOriginalFilename(stored.originalFilename());
            existing.setFileSize(stored.fileSize());
            existing.setWidth(stored.width());
            existing.setHeight(stored.height());
            existing = mediaRepository.save(existing);
        } catch (RuntimeException ex) {
            gcsStorageService.deleteSafely(stored.objectKey(), stored.thumbnailKey());
            throw ex;
        }

        if (mediaRepository.countByObjectKey(oldObjectKey) == 0) {
            gcsStorageService.deleteSafely(oldObjectKey, oldThumbKey);
        }
        return toDto(existing);
    }

    @Transactional
    public void deleteMedia(Long productId, Long mediaId) {
        findProduct(productId);
        ProductMedia media = mediaRepository.findByIdAndProductId(mediaId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found"));

        boolean wasPrimary = media.isPrimary();
        String oldObjectKey = media.getObjectKey();
        String oldThumbKey = media.getThumbnailKey();

        mediaRepository.delete(media);
        mediaRepository.flush();

        if (wasPrimary) {
            List<ProductMedia> remaining = mediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(productId);
            remaining.stream()
                    .filter(m -> "IMAGE".equals(m.getMediaType()))
                    .findFirst()
                    .ifPresent(nextPrimary -> {
                        nextPrimary.setPrimary(true);
                        mediaRepository.save(nextPrimary);
                    });
        }

        if (mediaRepository.countByObjectKey(oldObjectKey) == 0) {
            gcsStorageService.deleteSafely(oldObjectKey, oldThumbKey);
        }
        auditLogService.record("PRODUCT_MEDIA_DELETED", "ProductMedia", mediaId.toString(),
                Map.of("productId", productId, "objectKey", oldObjectKey));
    }

    @Transactional
    public ProductDtos.ProductMediaDto linkVariant(Long productId, Long mediaId, Long variantId) {
        findProduct(productId);
        ProductMedia media = mediaRepository.findByIdAndProductId(mediaId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Media item not found"));
        ProductVariant variant = resolveVariant(productId, variantId);
        media.setVariant(variant);
        return toDto(mediaRepository.save(media));
    }

    private Product findProduct(Long productId) {
        return productRepository.findByIdAndArchivedFalse(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
    }

    private ProductVariant resolveVariant(Long productId, Long variantId) {
        if (variantId == null) {
            return null;
        }
        return variantRepository.findByIdAndProductId(variantId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Variant does not belong to this product"));
    }

    public static ProductDtos.ProductMediaDto toDto(ProductMedia m) {
        return new ProductDtos.ProductMediaDto(
                m.getId(),
                m.getProduct().getId(),
                m.getVariant() != null ? m.getVariant().getId() : null,
                m.getStorageProvider(),
                m.getObjectKey(),
                m.getThumbnailKey(),
                m.getPublicUrl(),
                m.getThumbnailUrl(),
                m.getMediaType(),
                m.getMimeType(),
                m.getOriginalFilename(),
                m.getFileSize(),
                m.getWidth(),
                m.getHeight(),
                m.getAltText(),
                m.getDisplayOrder(),
                m.isPrimary(),
                m.getCreatedAt()
        );
    }
}
