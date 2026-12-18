package com.store.product;

import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import com.store.storage.GcsStorageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/products")
public class AdminProductController {

    private final ProductService productService;
    private final ProductMediaService productMediaService;

    public AdminProductController(ProductService productService, ProductMediaService productMediaService) {
        this.productService = productService;
        this.productMediaService = productMediaService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<PagedResponse<ProductDtos.ProductSummaryDto>>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean published,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(productService.listAdmin(q, categoryId, published, page, size)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductDetailDto>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(productService.getAdminById(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductDetailDto>> create(
            @Valid @RequestBody ProductDtos.ProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Product created", productService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductDetailDto>> update(
            @PathVariable Long id,
            @Valid @RequestBody ProductDtos.ProductRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Product updated", productService.update(id, request)));
    }

    @PatchMapping("/{id}/publish")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductDetailDto>> setPublished(
            @PathVariable Long id,
            @RequestBody PublishToggleRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Product publish state updated",
                productService.setPublished(id, request.published())));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<Void>> delete(
            @PathVariable Long id,
            @RequestParam(defaultValue = "false") boolean permanent) {
        productService.archiveOrDelete(id, permanent);
        return ResponseEntity.ok(ApiResponse.okMessage(permanent ? "Product permanently deleted" : "Product archived"));
    }

    // --- Advanced Multi-Media Upload & Gallery Endpoints (GCS + product_media) ---

    @GetMapping("/{id}/media")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<List<ProductDtos.ProductMediaDto>>> listMedia(
            @PathVariable Long id,
            @RequestParam(required = false) Long variantId) {
        return ResponseEntity.ok(ApiResponse.ok(productMediaService.listMedia(id, variantId)));
    }

    @PostMapping(value = "/{id}/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductMediaDto>> uploadSingleMedia(
            @PathVariable Long id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) Long variantId,
            @RequestParam(required = false) String altText,
            @RequestParam(required = false) Boolean isPrimary) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Media uploaded",
                        productMediaService.uploadSingle(id, file, variantId, altText, isPrimary)));
    }

    @PostMapping(value = "/{id}/media/batch", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<List<ProductDtos.ProductMediaDto>>> uploadBatchMedia(
            @PathVariable Long id,
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(required = false) Long variantId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Batch media uploaded",
                        productMediaService.uploadBatch(id, files, variantId)));
    }

    @PostMapping("/{id}/media/signed-upload")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<GcsStorageService.SignedUploadGrant>> createSignedUpload(
            @PathVariable Long id,
            @Valid @RequestBody ProductDtos.SignedMediaUploadRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(productMediaService.createSignedUploadUrl(id, request)));
    }

    @PostMapping("/{id}/media/confirm")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductMediaDto>> confirmSignedUpload(
            @PathVariable Long id,
            @Valid @RequestBody ProductDtos.ConfirmSignedMediaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Signed media registered",
                        productMediaService.confirmSignedUpload(id, request)));
    }

    @PutMapping("/{id}/media/reorder")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<List<ProductDtos.ProductMediaDto>>> reorderMedia(
            @PathVariable Long id,
            @Valid @RequestBody ProductDtos.ReorderMediaRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Gallery order saved",
                productMediaService.reorder(id, request.mediaIds())));
    }

    @PatchMapping("/{id}/media/{mediaId}/primary")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductMediaDto>> setPrimary(
            @PathVariable Long id,
            @PathVariable Long mediaId) {
        return ResponseEntity.ok(ApiResponse.ok("Primary image updated",
                productMediaService.setPrimary(id, mediaId)));
    }

    @PutMapping(value = "/{id}/media/{mediaId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductMediaDto>> replaceMedia(
            @PathVariable Long id,
            @PathVariable Long mediaId,
            @RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.ok("Media replaced",
                productMediaService.replaceMedia(id, mediaId, file)));
    }

    @PatchMapping("/{id}/media/{mediaId}/variant")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<ProductDtos.ProductMediaDto>> linkVariant(
            @PathVariable Long id,
            @PathVariable Long mediaId,
            @RequestParam(required = false) Long variantId) {
        return ResponseEntity.ok(ApiResponse.ok("Variant link updated",
                productMediaService.linkVariant(id, mediaId, variantId)));
    }

    @DeleteMapping("/{id}/media/{mediaId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<Void>> deleteMedia(
            @PathVariable Long id,
            @PathVariable Long mediaId) {
        productMediaService.deleteMedia(id, mediaId);
        return ResponseEntity.ok(ApiResponse.okMessage("Media deleted"));
    }

    public record PublishToggleRequest(boolean published) {}
}
