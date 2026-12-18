package com.store.review;

import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import com.store.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/api/v1/reviews/product/{productId}")
    public ResponseEntity<ApiResponse<ReviewService.ProductReviewsSummaryDto>> listForProduct(
            @PathVariable Long productId,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(ApiResponse.ok(reviewService.listForProduct(productId, sort, page, size)));
    }

    @GetMapping("/api/v1/reviews/product/{productId}/eligibility")
    public ResponseEntity<ApiResponse<Map<String, Boolean>>> checkEligibility(@PathVariable Long productId) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "eligible", reviewService.canUserReviewProduct(userId, productId))));
    }

    @PostMapping(value = "/api/v1/reviews/product/{productId}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ReviewService.ReviewDto>> createWithImages(
            @PathVariable Long productId,
            @RequestPart("review") @Valid ReviewService.CreateReviewRequest request,
            @RequestPart(value = "images", required = false) List<MultipartFile> images) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Review submitted",
                        reviewService.createReview(userId, productId, request, images)));
    }

    @PostMapping(value = "/api/v1/reviews/product/{productId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ReviewService.ReviewDto>> createJson(
            @PathVariable Long productId,
            @Valid @RequestBody ReviewService.CreateReviewRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Review submitted",
                        reviewService.createReview(userId, productId, request, List.of())));
    }

    @GetMapping("/api/v1/account/reviews")
    public ResponseEntity<ApiResponse<PagedResponse<ReviewService.ReviewDto>>> listMine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(reviewService.listMyReviews(userId, page, size)));
    }

    @PostMapping("/api/v1/reviews/{reviewId}/report")
    public ResponseEntity<ApiResponse<Void>> report(
            @PathVariable Long reviewId,
            @RequestBody(required = false) ReviewService.ReportReviewRequest request) {
        reviewService.reportReview(reviewId, request != null ? request.reason() : null);
        return ResponseEntity.ok(ApiResponse.okMessage("Review reported for moderation"));
    }

    @GetMapping("/api/v1/admin/reviews")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CUSTOMER_SUPPORT')")
    public ResponseEntity<ApiResponse<PagedResponse<ReviewService.ReviewDto>>> listAdmin(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "false") boolean onlyReported,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(reviewService.listForAdmin(status, onlyReported, page, size)));
    }

    @PatchMapping("/api/v1/admin/reviews/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CUSTOMER_SUPPORT')")
    public ResponseEntity<ApiResponse<ReviewService.ReviewDto>> moderate(
            @PathVariable Long id,
            @RequestBody ReviewService.ModerateReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Review updated", reviewService.moderate(id, request)));
    }

    @DeleteMapping("/api/v1/admin/reviews/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CUSTOMER_SUPPORT')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        reviewService.deleteReview(id);
        return ResponseEntity.ok(ApiResponse.okMessage("Review deleted"));
    }
}
