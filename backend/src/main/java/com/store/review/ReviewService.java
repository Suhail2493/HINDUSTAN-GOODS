package com.store.review;

import com.store.audit.AuditLogService;
import com.store.common.PagedResponse;
import com.store.customer.User;
import com.store.customer.UserRepository;
import com.store.exception.BadRequestException;
import com.store.exception.ConflictException;
import com.store.exception.ForbiddenException;
import com.store.exception.ResourceNotFoundException;
import com.store.order.OrderItem;
import com.store.order.OrderItemRepository;
import com.store.product.Product;
import com.store.product.ProductRepository;
import com.store.storage.GcsStorageService;
import com.store.storage.MediaCategory;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final OrderItemRepository orderItemRepository;
    private final GcsStorageService gcsStorageService;
    private final AuditLogService auditLogService;

    public ReviewService(ReviewRepository reviewRepository,
                         ProductRepository productRepository,
                         UserRepository userRepository,
                         OrderItemRepository orderItemRepository,
                         GcsStorageService gcsStorageService,
                         AuditLogService auditLogService) {
        this.reviewRepository = reviewRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.orderItemRepository = orderItemRepository;
        this.gcsStorageService = gcsStorageService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public ProductReviewsSummaryDto listForProduct(Long productId, String sortKey, int page, int size) {
        Product product = productRepository.findByIdAndArchivedFalse(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        Sort sort = switch (sortKey != null ? sortKey : "newest") {
            case "highest" -> Sort.by(Sort.Direction.DESC, "rating", "createdAt");
            case "lowest" -> Sort.by(Sort.Direction.ASC, "rating").and(Sort.by(Sort.Direction.DESC, "createdAt"));
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };

        Page<ReviewDto> pageResult = reviewRepository
                .findByProductIdAndStatus(productId, "APPROVED", PageRequest.of(page, Math.min(size, 50), sort))
                .map(this::toDto);

        List<Review> allApproved = reviewRepository.findByProductIdAndStatus(productId, "APPROVED");
        Map<Integer, Long> dist = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            dist.put(star, 0L);
        }
        for (Review r : allApproved) {
            dist.computeIfPresent(r.getRating(), (k, v) -> v + 1);
        }

        return new ProductReviewsSummaryDto(
                product.getAverageRating(),
                product.getReviewCount(),
                dist,
                PagedResponse.from(pageResult)
        );
    }

    @Transactional(readOnly = true)
    public boolean canUserReviewProduct(Long userId, Long productId) {
        return findUnreviewedEligibleItem(userId, productId).isPresent();
    }

    @Transactional
    public ReviewDto createReview(Long userId, Long productId, CreateReviewRequest req, List<MultipartFile> images) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Product product = productRepository.findByIdAndArchivedFalse(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        List<OrderItem> eligibleItems = orderItemRepository.findEligiblePurchaseItemsForReview(userId, productId);
        if (eligibleItems.isEmpty()) {
            throw new ForbiddenException("Only customers with a verified prepaid purchase of this product can submit a review");
        }

        OrderItem targetItem = eligibleItems.stream()
                .filter(oi -> !reviewRepository.existsByOrderItemId(oi.getId()))
                .findFirst()
                .orElseThrow(() -> new ConflictException("You have already reviewed this purchase"));

        Review review = new Review();
        review.setProduct(product);
        review.setUser(user);
        review.setOrderItem(targetItem);
        review.setRating(req.rating());
        review.setTitle(req.title().trim());
        review.setComment(req.comment().trim());
        review.setVerifiedPurchase(true);
        review.setStatus("APPROVED");

        if (images != null && !images.isEmpty()) {
            if (images.size() > 5) {
                throw new BadRequestException("Maximum 5 images allowed per review");
            }
            for (MultipartFile file : images) {
                if (!file.isEmpty()) {
                    var stored = gcsStorageService.uploadPublicMedia(file, MediaCategory.REVIEWS, false);
                    ReviewImage img = new ReviewImage();
                    img.setReview(review);
                    img.setObjectKey(stored.objectKey());
                    img.setUrl(stored.publicUrl());
                    review.getImages().add(img);
                }
            }
        }

        review = reviewRepository.save(review);
        recalculateProductRating(product);
        return toDto(review);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ReviewDto> listMyReviews(Long userId, int page, int size) {
        return PagedResponse.from(reviewRepository
                .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, Math.min(size, 50)))
                .map(this::toDto));
    }

    @Transactional
    public void reportReview(Long reviewId, String reason) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found"));
        review.setReportedCount(review.getReportedCount() + 1);
        if (reason != null && !reason.isBlank()) {
            review.setReportReason(reason.trim());
        }
        reviewRepository.save(review);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ReviewDto> listForAdmin(String status, boolean onlyReported, int page, int size) {
        return PagedResponse.from(reviewRepository
                .findForModeration(status, onlyReported, PageRequest.of(page, Math.min(size, 100)))
                .map(this::toDto));
    }

    @Transactional
    public ReviewDto moderate(Long reviewId, ModerateReviewRequest req) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found"));

        if (req.status() != null && !req.status().isBlank()) {
            String next = req.status().trim().toUpperCase(Locale.ROOT);
            if (!"APPROVED".equals(next) && !"HIDDEN".equals(next)) {
                throw new BadRequestException("Review status must be APPROVED or HIDDEN");
            }
            review.setStatus(next);
        }
        if (req.adminReply() != null) {
            review.setAdminReply(req.adminReply().trim());
            review.setAdminRepliedAt(Instant.now());
        }
        review = reviewRepository.save(review);
        recalculateProductRating(review.getProduct());

        auditLogService.record("REVIEW_MODERATED", "Review", reviewId.toString(),
                Map.of("status", review.getStatus()));
        return toDto(review);
    }

    @Transactional
    public void deleteReview(Long reviewId) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found"));
        Product product = review.getProduct();
        List<String> keys = review.getImages().stream().map(ReviewImage::getObjectKey).toList();
        reviewRepository.delete(review);
        reviewRepository.flush();

        for (String key : keys) {
            gcsStorageService.deleteSafely(key, null);
        }
        recalculateProductRating(product);
        auditLogService.record("REVIEW_DELETED", "Review", reviewId.toString(), Map.of());
    }

    private Optional<OrderItem> findUnreviewedEligibleItem(Long userId, Long productId) {
        return orderItemRepository.findEligiblePurchaseItemsForReview(userId, productId)
                .stream()
                .filter(oi -> !reviewRepository.existsByOrderItemId(oi.getId()))
                .findFirst();
    }

    private void recalculateProductRating(Product product) {
        List<Review> approved = reviewRepository.findByProductIdAndStatus(product.getId(), "APPROVED");
        int count = approved.size();
        if (count == 0) {
            product.setAverageRating(BigDecimal.ZERO);
            product.setReviewCount(0);
        } else {
            double avg = approved.stream().mapToInt(Review::getRating).average().orElse(0.0);
            product.setAverageRating(BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP));
            product.setReviewCount(count);
        }
        productRepository.save(product);
    }

    private ReviewDto toDto(Review r) {
        return new ReviewDto(
                r.getId(),
                r.getProduct().getId(),
                r.getProduct().getName(),
                r.getProduct().getSlug(),
                r.getUser().getFullName(),
                r.getRating(),
                r.getTitle(),
                r.getComment(),
                r.isVerifiedPurchase(),
                r.getStatus(),
                r.getReportedCount(),
                r.getReportReason(),
                r.getAdminReply(),
                r.getAdminRepliedAt(),
                r.getImages().stream().map(ReviewImage::getUrl).toList(),
                r.getCreatedAt()
        );
    }

    public record CreateReviewRequest(
            @Min(1) @Max(5) int rating,
            @NotBlank @Size(max = 180) String title,
            @NotBlank @Size(max = 3000) String comment
    ) {}

    public record ReportReviewRequest(@Size(max = 500) String reason) {}

    public record ModerateReviewRequest(String status, String adminReply) {}

    public record ReviewDto(
            Long id,
            Long productId,
            String productName,
            String productSlug,
            String authorName,
            int rating,
            String title,
            String comment,
            boolean verifiedPurchase,
            String status,
            int reportedCount,
            String reportReason,
            String adminReply,
            Instant adminRepliedAt,
            List<String> imageUrls,
            Instant createdAt
    ) {}

    public record ProductReviewsSummaryDto(
            BigDecimal averageRating,
            int totalReviews,
            Map<Integer, Long> ratingDistribution,
            PagedResponse<ReviewDto> reviews
    ) {}
}
