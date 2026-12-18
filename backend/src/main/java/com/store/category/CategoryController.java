package com.store.category;

import com.store.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping("/api/v1/categories")
    public ResponseEntity<ApiResponse<List<CategoryService.CategoryDto>>> listPublicTree() {
        return ResponseEntity.ok(ApiResponse.ok(categoryService.listPublicTree()));
    }

    @GetMapping("/api/v1/categories/{slug}")
    public ResponseEntity<ApiResponse<CategoryService.CategoryDto>> getBySlug(@PathVariable String slug) {
        return ResponseEntity.ok(ApiResponse.ok(categoryService.getBySlug(slug)));
    }

    @GetMapping("/api/v1/admin/categories")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<List<CategoryService.CategoryDto>>> listAdmin() {
        return ResponseEntity.ok(ApiResponse.ok(categoryService.listAllFlat()));
    }

    @PostMapping("/api/v1/admin/categories")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<CategoryService.CategoryDto>> create(
            @Valid @RequestBody CategoryService.CategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Category created", categoryService.create(request)));
    }

    @PutMapping("/api/v1/admin/categories/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<CategoryService.CategoryDto>> update(
            @PathVariable Long id,
            @Valid @RequestBody CategoryService.CategoryRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Category updated", categoryService.update(id, request)));
    }

    @PostMapping(value = "/api/v1/admin/categories/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<CategoryService.CategoryDto>> uploadImage(
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.ok("Category image uploaded", categoryService.uploadImage(id, file)));
    }

    @DeleteMapping("/api/v1/admin/categories/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        categoryService.delete(id);
        return ResponseEntity.ok(ApiResponse.okMessage("Category deleted"));
    }
}
