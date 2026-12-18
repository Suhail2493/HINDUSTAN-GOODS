package com.store.wishlist;

import com.store.common.ApiResponse;
import com.store.exception.ResourceNotFoundException;
import com.store.product.*;
import com.store.security.SecurityUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/v1/account/wishlist")
public class WishlistController {

    private final WishlistRepository wishlistRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductService productService;

    public WishlistController(WishlistRepository wishlistRepository,
                              ProductRepository productRepository,
                              ProductVariantRepository variantRepository,
                              ProductService productService) {
        this.wishlistRepository = wishlistRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.productService = productService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<ProductDtos.ProductSummaryDto>>> list() {
        Long userId = SecurityUtils.requireCurrentUserId();
        List<ProductDtos.ProductSummaryDto> items = wishlistRepository.findByUserId(userId)
                .map(w -> w.getItems().stream()
                        .filter(i -> !i.getProduct().isArchived() && i.getProduct().isPublished())
                        .map(i -> productService.toSummaryDto(i.getProduct()))
                        .toList())
                .orElse(List.of());
        return ResponseEntity.ok(ApiResponse.ok(items));
    }

    @PostMapping("/{productId}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> add(
            @PathVariable Long productId,
            @RequestParam(required = false) Long variantId) {
        Long userId = SecurityUtils.requireCurrentUserId();
        Wishlist wishlist = wishlistRepository.findByUserId(userId).orElseGet(() -> {
            Wishlist w = new Wishlist();
            w.setUserId(userId);
            return wishlistRepository.save(w);
        });

        Product product = productRepository.findByIdAndArchivedFalse(productId)
                .filter(Product::isPublished)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        ProductVariant variant = variantId != null
                ? variantRepository.findByIdAndProductId(variantId, productId).orElse(null)
                : null;

        boolean exists = wishlist.getItems().stream()
                .anyMatch(i -> i.getProduct().getId().equals(productId)
                        && Objects.equals(i.getVariant() != null ? i.getVariant().getId() : null,
                                variant != null ? variant.getId() : null));
        if (!exists) {
            WishlistItem item = new WishlistItem();
            item.setWishlist(wishlist);
            item.setProduct(product);
            item.setVariant(variant);
            wishlist.getItems().add(item);
            wishlistRepository.save(wishlist);
        }
        return ResponseEntity.ok(ApiResponse.okMessage("Added to wishlist"));
    }

    @DeleteMapping("/{productId}")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> remove(@PathVariable Long productId) {
        Long userId = SecurityUtils.requireCurrentUserId();
        wishlistRepository.findByUserId(userId).ifPresent(wishlist -> {
            wishlist.getItems().removeIf(i -> i.getProduct().getId().equals(productId));
            wishlistRepository.save(wishlist);
        });
        return ResponseEntity.ok(ApiResponse.okMessage("Removed from wishlist"));
    }
}
