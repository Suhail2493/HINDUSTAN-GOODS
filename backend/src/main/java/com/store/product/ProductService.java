package com.store.product;

import com.store.audit.AuditLogService;
import com.store.category.Category;
import com.store.category.CategoryRepository;
import com.store.common.PagedResponse;
import com.store.common.SlugUtils;
import com.store.exception.BadRequestException;
import com.store.exception.ConflictException;
import com.store.exception.ResourceNotFoundException;
import com.store.inventory.InventoryService;
import com.store.storage.GcsStorageService;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductMediaRepository mediaRepository;
    private final InventoryService inventoryService;
    private final GcsStorageService gcsStorageService;
    private final AuditLogService auditLogService;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          ProductVariantRepository variantRepository,
                          ProductMediaRepository mediaRepository,
                          InventoryService inventoryService,
                          GcsStorageService gcsStorageService,
                          AuditLogService auditLogService) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.variantRepository = variantRepository;
        this.mediaRepository = mediaRepository;
        this.inventoryService = inventoryService;
        this.gcsStorageService = gcsStorageService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductDtos.ProductSummaryDto> searchPublic(
            String q,
            String categorySlug,
            String subcategorySlug,
            String brand,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            BigDecimal minRating,
            Boolean inStock,
            Boolean featured,
            Boolean bestseller,
            Boolean trending,
            Boolean newArrival,
            Boolean discounted,
            String sortKey,
            int page,
            int size) {

        Set<Long> categoryIds = resolveCategoryFilterIds(categorySlug, subcategorySlug);
        Specification<Product> spec = buildSpec(
                true, q, categoryIds, brand, minPrice, maxPrice, minRating,
                inStock, featured, bestseller, trending, newArrival, discounted);

        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 60), resolveSort(sortKey));
        Page<Product> result = productRepository.findAll(spec, pageable);
        return PagedResponse.from(result.map(this::toSummaryDto));
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductDtos.ProductSummaryDto> listAdmin(
            String q, Long categoryId, Boolean published, int page, int size) {
        Set<Long> categoryIds = categoryId != null ? Set.of(categoryId) : null;
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("archived")));
            if (published != null) {
                predicates.add(cb.equal(root.get("published"), published));
            }
            if (categoryIds != null) {
                predicates.add(root.get("category").get("id").in(categoryIds));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("brand"), "")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        return PagedResponse.from(productRepository.findAll(spec, pageable).map(this::toSummaryDto));
    }

    @Transactional(readOnly = true)
    public ProductDtos.SearchSuggestionsDto suggestions(String q) {
        if (q == null || q.isBlank()) {
            return new ProductDtos.SearchSuggestionsDto(List.of(), List.of());
        }
        String trimmed = q.trim();
        List<ProductDtos.ProductSummaryDto> products = productRepository
                .searchSuggestions(trimmed, PageRequest.of(0, 6))
                .getContent()
                .stream()
                .map(this::toSummaryDto)
                .toList();

        List<String> brands = productRepository.findDistinctActiveBrands().stream()
                .filter(b -> b.toLowerCase(Locale.ROOT).contains(trimmed.toLowerCase(Locale.ROOT)))
                .limit(5)
                .toList();

        return new ProductDtos.SearchSuggestionsDto(products, brands);
    }

    @Transactional(readOnly = true)
    public List<String> listActiveBrands() {
        return productRepository.findDistinctActiveBrands();
    }

    @Transactional(readOnly = true)
    public ProductDtos.ProductDetailDto getPublicBySlug(String slug) {
        Product product = productRepository.findBySlugAndArchivedFalse(slug)
                .filter(Product::isPublished)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        return toDetailDto(product, true);
    }

    @Transactional(readOnly = true)
    public ProductDtos.ProductDetailDto getAdminById(Long id) {
        Product product = productRepository.findByIdAndArchivedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        return toDetailDto(product, false);
    }

    @Transactional
    public ProductDtos.ProductDetailDto create(ProductDtos.ProductRequest request) {
        String slug = resolveSlug(request.slug(), request.name());
        if (productRepository.existsBySlug(slug)) {
            throw new ConflictException("Product slug already exists: " + slug);
        }
        String sku = request.sku().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsBySku(sku)) {
            throw new ConflictException("Product SKU already exists: " + sku);
        }
        validatePricing(request.regularPrice(), request.discountedPrice());

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        Product product = new Product();
        product.setCategory(category);
        applyFields(product, request, slug, sku);
        product = productRepository.save(product);

        if (request.variants() != null && !request.variants().isEmpty()) {
            syncVariants(product, request.variants(), true);
        } else {
            inventoryService.initializeInventory(
                    product,
                    null,
                    product.getSku(),
                    request.initialStock() != null ? request.initialStock() : 0,
                    request.lowStockThreshold() != null ? request.lowStockThreshold() : 5
            );
        }

        auditLogService.record("PRODUCT_CREATED", "Product", product.getId().toString(),
                Map.of("sku", product.getSku(), "name", product.getName()));
        return toDetailDto(product, false);
    }

    @Transactional
    public ProductDtos.ProductDetailDto update(Long id, ProductDtos.ProductRequest request) {
        Product product = productRepository.findByIdAndArchivedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        String slug = resolveSlug(request.slug(), request.name());
        if (productRepository.existsBySlugAndIdNot(slug, id)) {
            throw new ConflictException("Product slug already exists: " + slug);
        }
        String sku = request.sku().trim().toUpperCase(Locale.ROOT);
        if (productRepository.existsBySkuAndIdNot(sku, id)) {
            throw new ConflictException("Product SKU already exists: " + sku);
        }
        validatePricing(request.regularPrice(), request.discountedPrice());

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        product.setCategory(category);
        applyFields(product, request, slug, sku);
        product = productRepository.save(product);

        if (request.variants() != null) {
            syncVariants(product, request.variants(), false);
        }

        auditLogService.record("PRODUCT_UPDATED", "Product", id.toString(),
                Map.of("sku", product.getSku(), "name", product.getName()));
        return toDetailDto(product, false);
    }

    @Transactional
    public ProductDtos.ProductDetailDto setPublished(Long id, boolean published) {
        Product product = productRepository.findByIdAndArchivedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        product.setPublished(published);
        product = productRepository.save(product);
        auditLogService.record(published ? "PRODUCT_PUBLISHED" : "PRODUCT_UNPUBLISHED",
                "Product", id.toString(), Map.of("sku", product.getSku()));
        return toDetailDto(product, false);
    }

    @Transactional
    public void archiveOrDelete(Long id, boolean permanent) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        if (!permanent) {
            product.setArchived(true);
            product.setPublished(false);
            productRepository.save(product);
            auditLogService.record("PRODUCT_ARCHIVED", "Product", id.toString(),
                    Map.of("sku", product.getSku()));
            return;
        }

        List<ProductMedia> mediaList = mediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(id);
        List<String[]> keysToDelete = mediaList.stream()
                .map(m -> new String[]{m.getObjectKey(), m.getThumbnailKey()})
                .toList();

        productRepository.delete(product);
        productRepository.flush();

        for (String[] pair : keysToDelete) {
            if (mediaRepository.countByObjectKey(pair[0]) == 0) {
                gcsStorageService.deleteSafely(pair[0], pair[1]);
            }
        }
        auditLogService.record("PRODUCT_DELETED", "Product", id.toString(),
                Map.of("sku", product.getSku()));
    }

    private void syncVariants(Product product, List<ProductDtos.VariantRequest> variantRequests, boolean isNewProduct) {
        for (ProductDtos.VariantRequest vr : variantRequests) {
            String variantSku = vr.sku().trim().toUpperCase(Locale.ROOT);
            if (vr.id() == null) {
                if (variantRepository.existsBySku(variantSku)) {
                    throw new ConflictException("Variant SKU already exists: " + variantSku);
                }
                ProductVariant variant = new ProductVariant();
                variant.setProduct(product);
                variant.setSku(variantSku);
                variant.setVariantName(vr.variantName().trim());
                variant.setColor(vr.color());
                variant.setSize(vr.size());
                variant.setModelOption(vr.modelOption());
                variant.setPriceOverride(vr.priceOverride());
                variant.setDiscountedPriceOverride(vr.discountedPriceOverride());
                variant.setActive(vr.active() == null || vr.active());
                variant = variantRepository.save(variant);
                product.getVariants().add(variant);

                inventoryService.initializeInventory(
                        product,
                        variant,
                        variant.getSku(),
                        vr.initialStock() != null ? vr.initialStock() : 0,
                        vr.lowStockThreshold() != null ? vr.lowStockThreshold() : 5
                );
            } else {
                ProductVariant variant = variantRepository.findByIdAndProductId(vr.id(), product.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Variant not found"));
                if (variantRepository.existsBySkuAndIdNot(variantSku, vr.id())) {
                    throw new ConflictException("Variant SKU already exists: " + variantSku);
                }
                variant.setSku(variantSku);
                variant.setVariantName(vr.variantName().trim());
                variant.setColor(vr.color());
                variant.setSize(vr.size());
                variant.setModelOption(vr.modelOption());
                variant.setPriceOverride(vr.priceOverride());
                variant.setDiscountedPriceOverride(vr.discountedPriceOverride());
                variant.setActive(vr.active() == null || vr.active());
                variantRepository.save(variant);
            }
        }
    }

    private void applyFields(Product p, ProductDtos.ProductRequest req, String slug, String sku) {
        p.setName(req.name().trim());
        p.setSlug(slug);
        p.setSku(sku);
        p.setBrand(req.brand() != null ? req.brand().trim() : null);
        p.setShortDescription(req.shortDescription());
        p.setDescription(req.description());
        p.setSpecificationsJson(req.specificationsJson());
        p.setRegularPrice(req.regularPrice());
        p.setDiscountedPrice(req.discountedPrice());
        p.setTaxRate(req.taxRate() != null ? req.taxRate() : BigDecimal.ZERO);
        p.setWeightGrams(req.weightGrams());
        p.setFeatured(Boolean.TRUE.equals(req.isFeatured()));
        p.setBestseller(Boolean.TRUE.equals(req.isBestseller()));
        p.setTrending(Boolean.TRUE.equals(req.isTrending()));
        p.setNewArrival(req.isNewArrival() == null || req.isNewArrival());
        p.setPublished(Boolean.TRUE.equals(req.published()));
        p.setMetaTitle(req.metaTitle() != null && !req.metaTitle().isBlank() ? req.metaTitle() : req.name().trim());
        p.setMetaDescription(req.metaDescription() != null && !req.metaDescription().isBlank()
                ? req.metaDescription() : req.shortDescription());
        p.setMetaKeywords(req.metaKeywords());
    }

    private void validatePricing(BigDecimal regularPrice, BigDecimal discountedPrice) {
        if (discountedPrice != null && discountedPrice.compareTo(regularPrice) >= 0) {
            throw new BadRequestException("Discounted price must be less than regular price");
        }
    }

    private String resolveSlug(String requestedSlug, String name) {
        String source = (requestedSlug != null && !requestedSlug.isBlank()) ? requestedSlug : name;
        String slug = SlugUtils.toSlug(source);
        if (slug.isBlank()) {
            throw new BadRequestException("Valid product name or slug is required");
        }
        return slug;
    }

    private Set<Long> resolveCategoryFilterIds(String categorySlug, String subcategorySlug) {
        String targetSlug = (subcategorySlug != null && !subcategorySlug.isBlank()) ? subcategorySlug : categorySlug;
        if (targetSlug == null || targetSlug.isBlank()) {
            return null;
        }
        Category category = categoryRepository.findBySlug(targetSlug.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Category not found: " + targetSlug));
        Set<Long> ids = new LinkedHashSet<>();
        collectCategoryIds(category, ids);
        return ids;
    }

    private void collectCategoryIds(Category category, Set<Long> ids) {
        ids.add(category.getId());
        for (Category child : categoryRepository.findByParentId(category.getId())) {
            collectCategoryIds(child, ids);
        }
    }

    private Specification<Product> buildSpec(
            boolean onlyPublished,
            String q,
            Set<Long> categoryIds,
            String brand,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            BigDecimal minRating,
            Boolean inStock,
            Boolean featured,
            Boolean bestseller,
            Boolean trending,
            Boolean newArrival,
            Boolean discounted) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("archived")));
            if (onlyPublished) {
                predicates.add(cb.isTrue(root.get("published")));
            }
            if (categoryIds != null && !categoryIds.isEmpty()) {
                predicates.add(root.get("category").get("id").in(categoryIds));
            }
            if (brand != null && !brand.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("brand")), brand.trim().toLowerCase(Locale.ROOT)));
            }
            Expression<BigDecimal> effectivePrice = cb.coalesce(root.get("discountedPrice"), root.get("regularPrice"));
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(effectivePrice, minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(effectivePrice, maxPrice));
            }
            if (minRating != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("averageRating"), minRating));
            }
            if (Boolean.TRUE.equals(featured)) {
                predicates.add(cb.isTrue(root.get("isFeatured")));
            }
            if (Boolean.TRUE.equals(bestseller)) {
                predicates.add(cb.isTrue(root.get("isBestseller")));
            }
            if (Boolean.TRUE.equals(trending)) {
                predicates.add(cb.isTrue(root.get("isTrending")));
            }
            if (Boolean.TRUE.equals(newArrival)) {
                predicates.add(cb.isTrue(root.get("isNewArrival")));
            }
            if (Boolean.TRUE.equals(discounted)) {
                predicates.add(cb.isNotNull(root.get("discountedPrice")));
                predicates.add(cb.lessThan(root.get("discountedPrice"), root.get("regularPrice")));
            }
            if (q != null && !q.isBlank()) {
                var catJoin = root.join("category", JoinType.LEFT);
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("sku")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("brand"), "")), pattern),
                        cb.like(cb.lower(catJoin.get("name")), pattern)
                ));
            }
            if (Boolean.TRUE.equals(inStock)) {
                var sub = query.subquery(Long.class);
                var invRoot = sub.from(com.store.inventory.Inventory.class);
                sub.select(invRoot.get("product").get("id"));
                sub.where(
                        cb.equal(invRoot.get("product").get("id"), root.get("id")),
                        cb.greaterThan(cb.diff(invRoot.get("quantityAvailable"), invRoot.get("quantityReserved")), 0)
                );
                predicates.add(cb.exists(sub));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Sort resolveSort(String sortKey) {
        if (sortKey == null) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        return switch (sortKey) {
            case "price_asc" -> Sort.by(Sort.Direction.ASC, "regularPrice");
            case "price_desc" -> Sort.by(Sort.Direction.DESC, "regularPrice");
            case "popularity" -> Sort.by(Sort.Direction.DESC, "totalSold", "reviewCount");
            case "rating" -> Sort.by(Sort.Direction.DESC, "averageRating", "reviewCount");
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
    }

    public ProductDtos.ProductSummaryDto toSummaryDto(Product p) {
        List<ProductMedia> mediaList = mediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(p.getId());
        ProductMedia primary = mediaList.stream()
                .filter(ProductMedia::isPrimary)
                .findFirst()
                .orElseGet(() -> mediaList.stream()
                        .filter(m -> "IMAGE".equals(m.getMediaType()))
                        .findFirst()
                        .orElse(null));

        int stock = inventoryService.getSellableStock(p.getId(), null);
        return new ProductDtos.ProductSummaryDto(
                p.getId(),
                p.getName(),
                p.getSlug(),
                p.getSku(),
                p.getBrand(),
                p.getCategory().getId(),
                p.getCategory().getName(),
                p.getCategory().getSlug(),
                p.getRegularPrice(),
                p.getDiscountedPrice(),
                p.getEffectivePrice(),
                p.getDiscountPercentage(),
                p.getAverageRating(),
                p.getReviewCount(),
                p.getTotalSold(),
                stock,
                stock > 0,
                p.isFeatured(),
                p.isBestseller(),
                p.isTrending(),
                p.isNewArrival(),
                p.isPublished(),
                primary != null ? primary.getPublicUrl() : null,
                primary != null ? (primary.getThumbnailUrl() != null ? primary.getThumbnailUrl() : primary.getPublicUrl()) : null
        );
    }

    public ProductDtos.ProductDetailDto toDetailDto(Product p, boolean includeRelated) {
        List<ProductDtos.ProductMediaDto> mediaDtos = mediaRepository
                .findByProductIdOrderByDisplayOrderAscIdAsc(p.getId())
                .stream()
                .map(ProductMediaService::toDto)
                .toList();

        List<ProductDtos.ProductVariantDto> variantDtos = variantRepository
                .findByProductIdOrderByIdAsc(p.getId())
                .stream()
                .map(v -> {
                    int stock = inventoryService.getSellableStock(p.getId(), v.getId());
                    List<ProductDtos.ProductMediaDto> variantMedia = mediaDtos.stream()
                            .filter(m -> Objects.equals(m.variantId(), v.getId()))
                            .toList();
                    return new ProductDtos.ProductVariantDto(
                            v.getId(),
                            p.getId(),
                            v.getSku(),
                            v.getVariantName(),
                            v.getColor(),
                            v.getSize(),
                            v.getModelOption(),
                            v.resolveRegularPrice(p),
                            v.resolveEffectivePrice(p),
                            v.getPriceOverride(),
                            v.getDiscountedPriceOverride(),
                            stock,
                            v.isActive(),
                            variantMedia
                    );
                })
                .toList();

        int totalStock = inventoryService.getSellableStock(p.getId(), null);
        List<ProductDtos.ProductSummaryDto> related = includeRelated
                ? productRepository
                    .findTop10ByPublishedTrueAndArchivedFalseAndCategoryIdAndIdNotOrderByTotalSoldDesc(
                            p.getCategory().getId(), p.getId())
                    .stream()
                    .limit(4)
                    .map(this::toSummaryDto)
                    .toList()
                : List.of();

        return new ProductDtos.ProductDetailDto(
                p.getId(),
                p.getName(),
                p.getSlug(),
                p.getSku(),
                p.getBrand(),
                p.getCategory().getId(),
                p.getCategory().getName(),
                p.getCategory().getSlug(),
                p.getShortDescription(),
                p.getDescription(),
                p.getSpecificationsJson(),
                p.getRegularPrice(),
                p.getDiscountedPrice(),
                p.getEffectivePrice(),
                p.getDiscountPercentage(),
                p.getTaxRate(),
                p.getWeightGrams(),
                p.getAverageRating(),
                p.getReviewCount(),
                p.getTotalSold(),
                totalStock,
                totalStock > 0,
                p.isFeatured(),
                p.isBestseller(),
                p.isTrending(),
                p.isNewArrival(),
                p.isPublished(),
                p.getMetaTitle(),
                p.getMetaDescription(),
                p.getMetaKeywords(),
                mediaDtos,
                variantDtos,
                related,
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
