package com.store.product;

import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<ProductDtos.ProductSummaryDto>>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String subcategory,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) Boolean featured,
            @RequestParam(required = false) Boolean bestseller,
            @RequestParam(required = false) Boolean trending,
            @RequestParam(required = false) Boolean newArrival,
            @RequestParam(required = false) Boolean discounted,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "16") int size) {
        return ResponseEntity.ok(ApiResponse.ok(productService.searchPublic(
                q, category, subcategory, brand, minPrice, maxPrice, minRating,
                inStock, featured, bestseller, trending, newArrival, discounted, sort, page, size)));
    }

    @GetMapping("/suggestions")
    public ResponseEntity<ApiResponse<ProductDtos.SearchSuggestionsDto>> suggestions(
            @RequestParam(defaultValue = "") String q) {
        return ResponseEntity.ok(ApiResponse.ok(productService.suggestions(q)));
    }

    @GetMapping("/brands")
    public ResponseEntity<ApiResponse<List<String>>> brands() {
        return ResponseEntity.ok(ApiResponse.ok(productService.listActiveBrands()));
    }

    @GetMapping("/{slug}")
    public ResponseEntity<ApiResponse<ProductDtos.ProductDetailDto>> getBySlug(@PathVariable String slug) {
        return ResponseEntity.ok(ApiResponse.ok(productService.getPublicBySlug(slug)));
    }
}
