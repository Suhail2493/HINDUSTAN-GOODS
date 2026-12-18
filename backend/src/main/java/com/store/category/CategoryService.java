package com.store.category;

import com.store.audit.AuditLogService;
import com.store.common.SlugUtils;
import com.store.exception.BadRequestException;
import com.store.exception.ConflictException;
import com.store.exception.ResourceNotFoundException;
import com.store.storage.GcsStorageService;
import com.store.storage.MediaCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final GcsStorageService gcsStorageService;
    private final AuditLogService auditLogService;

    public CategoryService(CategoryRepository categoryRepository,
                           GcsStorageService gcsStorageService,
                           AuditLogService auditLogService) {
        this.categoryRepository = categoryRepository;
        this.gcsStorageService = gcsStorageService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<CategoryDto> listPublicTree() {
        return categoryRepository.findByParentIsNullAndActiveTrueOrderByDisplayOrderAscNameAsc()
                .stream()
                .map(c -> toDto(c, true))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryDto> listAllFlat() {
        return categoryRepository.findAllByOrderByDisplayOrderAscNameAsc()
                .stream()
                .map(c -> toDto(c, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryDto getBySlug(String slug) {
        Category category = categoryRepository.findBySlug(slug)
                .filter(Category::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        return toDto(category, true);
    }

    @Transactional
    public CategoryDto create(CategoryRequest request) {
        String slug = resolveSlug(request.slug(), request.name());
        if (categoryRepository.existsBySlug(slug)) {
            throw new ConflictException("Category slug already exists: " + slug);
        }

        Category category = new Category();
        applyFields(category, request, slug, null);
        category = categoryRepository.save(category);
        auditLogService.record("CATEGORY_CREATED", "Category", category.getId().toString(),
                Map.of("name", category.getName(), "slug", category.getSlug()));
        return toDto(category, false);
    }

    @Transactional
    public CategoryDto update(Long id, CategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        String slug = resolveSlug(request.slug(), request.name());
        if (categoryRepository.existsBySlugAndIdNot(slug, id)) {
            throw new ConflictException("Category slug already exists: " + slug);
        }

        applyFields(category, request, slug, id);
        category = categoryRepository.save(category);
        auditLogService.record("CATEGORY_UPDATED", "Category", id.toString(),
                Map.of("name", category.getName(), "slug", category.getSlug()));
        return toDto(category, false);
    }

    @Transactional
    public CategoryDto uploadImage(Long id, MultipartFile file) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        String oldKey = category.getImageObjectKey();
        var uploaded = gcsStorageService.uploadPublicMedia(file, MediaCategory.CATEGORIES, false);

        category.setImageObjectKey(uploaded.objectKey());
        category.setImageUrl(uploaded.publicUrl());
        category = categoryRepository.save(category);

        if (oldKey != null && !oldKey.isBlank() && categoryRepository.countByImageObjectKey(oldKey) == 0) {
            gcsStorageService.deleteSafely(oldKey, null);
        }

        auditLogService.record("CATEGORY_IMAGE_UPLOADED", "Category", id.toString(),
                Map.of("objectKey", uploaded.objectKey()));
        return toDto(category, false);
    }

    @Transactional
    public void delete(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        if (!categoryRepository.findByParentId(id).isEmpty()) {
            throw new BadRequestException("Delete or reassign subcategories before deleting this category");
        }
        String oldKey = category.getImageObjectKey();
        categoryRepository.delete(category);
        if (oldKey != null && !oldKey.isBlank() && categoryRepository.countByImageObjectKey(oldKey) == 0) {
            gcsStorageService.deleteSafely(oldKey, null);
        }
        auditLogService.record("CATEGORY_DELETED", "Category", id.toString(),
                Map.of("name", category.getName()));
    }

    private void applyFields(Category category, CategoryRequest req, String slug, Long selfId) {
        if (req.parentId() != null) {
            if (req.parentId().equals(selfId)) {
                throw new BadRequestException("Category cannot be its own parent");
            }
            Category parent = categoryRepository.findById(req.parentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent category not found"));
            category.setParent(parent);
        } else {
            category.setParent(null);
        }

        category.setName(req.name().trim());
        category.setSlug(slug);
        category.setDescription(req.description());
        category.setMetaTitle(req.metaTitle());
        category.setMetaDescription(req.metaDescription());
        category.setDisplayOrder(req.displayOrder() != null ? req.displayOrder() : 0);
        category.setFeatured(Boolean.TRUE.equals(req.isFeatured()));
        category.setActive(req.active() == null || req.active());
    }

    private String resolveSlug(String requestedSlug, String name) {
        String source = (requestedSlug != null && !requestedSlug.isBlank()) ? requestedSlug : name;
        String slug = SlugUtils.toSlug(source);
        if (slug.isBlank()) {
            throw new BadRequestException("Valid category name or slug is required");
        }
        return slug;
    }

    public CategoryDto toDto(Category c, boolean includeActiveChildren) {
        List<CategoryDto> children = includeActiveChildren
                ? c.getChildren().stream()
                    .filter(Category::isActive)
                    .map(child -> toDto(child, true))
                    .toList()
                : List.of();
        return new CategoryDto(
                c.getId(),
                c.getParent() != null ? c.getParent().getId() : null,
                c.getParent() != null ? c.getParent().getName() : null,
                c.getName(),
                c.getSlug(),
                c.getDescription(),
                c.getImageUrl(),
                c.getMetaTitle(),
                c.getMetaDescription(),
                c.getDisplayOrder(),
                c.isFeatured(),
                c.isActive(),
                children
        );
    }

    public record CategoryRequest(
            Long parentId,
            @NotBlank @Size(max = 120) String name,
            @Size(max = 150) String slug,
            String description,
            @Size(max = 180) String metaTitle,
            @Size(max = 320) String metaDescription,
            Integer displayOrder,
            Boolean isFeatured,
            Boolean active
    ) {}

    public record CategoryDto(
            Long id,
            Long parentId,
            String parentName,
            String name,
            String slug,
            String description,
            String imageUrl,
            String metaTitle,
            String metaDescription,
            int displayOrder,
            boolean isFeatured,
            boolean active,
            List<CategoryDto> children
    ) {}
}
