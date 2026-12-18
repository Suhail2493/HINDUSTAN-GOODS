package com.store.coupon;

import com.store.audit.AuditLogService;
import com.store.common.PagedResponse;
import com.store.exception.BadRequestException;
import com.store.exception.ConflictException;
import com.store.exception.ResourceNotFoundException;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;

@Service
public class CouponService {

    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;
    private final AuditLogService auditLogService;

    public CouponService(CouponRepository couponRepository,
                         CouponUsageRepository couponUsageRepository,
                         AuditLogService auditLogService) {
        this.couponRepository = couponRepository;
        this.couponUsageRepository = couponUsageRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public CouponEvaluation evaluateForOrder(String rawCode, BigDecimal eligibleSubtotal, Long userId) {
        if (rawCode == null || rawCode.isBlank()) {
            return new CouponEvaluation(null, null, BigDecimal.ZERO);
        }
        String code = rawCode.trim().toUpperCase(Locale.ROOT);
        Coupon coupon = couponRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new BadRequestException("Invalid coupon code"));

        Instant now = Instant.now();
        if (!coupon.isActive()) {
            throw new BadRequestException("This coupon is no longer active");
        }
        if (now.isBefore(coupon.getStartsAt())) {
            throw new BadRequestException("This coupon is not active yet");
        }
        if (now.isAfter(coupon.getExpiresAt())) {
            throw new BadRequestException("This coupon has expired");
        }
        if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
            throw new BadRequestException("This coupon usage limit has been reached");
        }
        if (userId != null) {
            long userUsage = couponUsageRepository.countByCouponIdAndUserId(coupon.getId(), userId);
            if (userUsage >= coupon.getPerCustomerLimit()) {
                throw new BadRequestException("You have already reached the usage limit for this coupon");
            }
        }
        if (eligibleSubtotal.compareTo(coupon.getMinOrderValue()) < 0) {
            throw new BadRequestException("Minimum order value of ₹" + coupon.getMinOrderValue()
                    + " is required for coupon " + coupon.getCode());
        }

        BigDecimal discount;
        if ("PERCENTAGE".equals(coupon.getDiscountType())) {
            discount = eligibleSubtotal.multiply(coupon.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            if (coupon.getMaxDiscountAmount() != null
                    && discount.compareTo(coupon.getMaxDiscountAmount()) > 0) {
                discount = coupon.getMaxDiscountAmount();
            }
        } else {
            discount = coupon.getDiscountValue();
        }
        if (discount.compareTo(eligibleSubtotal) > 0) {
            discount = eligibleSubtotal;
        }
        return new CouponEvaluation(coupon, coupon.getCode(), discount.setScale(2, RoundingMode.HALF_UP));
    }

    @Transactional
    public void recordUsage(Coupon coupon, Long userId, Long orderId, BigDecimal discountApplied) {
        if (coupon == null || couponUsageRepository.existsByCouponIdAndOrderId(coupon.getId(), orderId)) {
            return;
        }
        CouponUsage usage = new CouponUsage();
        usage.setCoupon(coupon);
        usage.setUserId(userId);
        usage.setOrderId(orderId);
        usage.setDiscountApplied(discountApplied);
        couponUsageRepository.save(usage);

        coupon.setUsedCount(coupon.getUsedCount() + 1);
        couponRepository.save(coupon);
    }

    @Transactional(readOnly = true)
    public PagedResponse<CouponDto> listAll(int page, int size) {
        var pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        return PagedResponse.from(couponRepository.findAll(pageable).map(this::toDto));
    }

    @Transactional
    public CouponDto create(CouponRequest req) {
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if (couponRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Coupon code already exists: " + code);
        }
        validateCouponRequest(req);
        Coupon coupon = new Coupon();
        applyFields(coupon, req, code);
        coupon = couponRepository.save(coupon);
        auditLogService.record("COUPON_CREATED", "Coupon", coupon.getId().toString(),
                Map.of("code", coupon.getCode()));
        return toDto(coupon);
    }

    @Transactional
    public CouponDto update(Long id, CouponRequest req) {
        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found"));
        String code = req.code().trim().toUpperCase(Locale.ROOT);
        if (couponRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new ConflictException("Coupon code already exists: " + code);
        }
        validateCouponRequest(req);
        applyFields(coupon, req, code);
        coupon = couponRepository.save(coupon);
        auditLogService.record("COUPON_UPDATED", "Coupon", id.toString(),
                Map.of("code", coupon.getCode()));
        return toDto(coupon);
    }

    @Transactional
    public void delete(Long id) {
        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found"));
        couponRepository.delete(coupon);
        auditLogService.record("COUPON_DELETED", "Coupon", id.toString(), Map.of("code", coupon.getCode()));
    }

    private void validateCouponRequest(CouponRequest req) {
        String type = req.discountType().trim().toUpperCase(Locale.ROOT);
        if (!"PERCENTAGE".equals(type) && !"FIXED".equals(type)) {
            throw new BadRequestException("discountType must be PERCENTAGE or FIXED");
        }
        if ("PERCENTAGE".equals(type) && req.discountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BadRequestException("Percentage discount cannot exceed 100%");
        }
        if (req.expiresAt().isBefore(req.startsAt())) {
            throw new BadRequestException("Expiry date must be after start date");
        }
    }

    private void applyFields(Coupon c, CouponRequest req, String code) {
        c.setCode(code);
        c.setDescription(req.description());
        c.setDiscountType(req.discountType().trim().toUpperCase(Locale.ROOT));
        c.setDiscountValue(req.discountValue());
        c.setMinOrderValue(req.minOrderValue() != null ? req.minOrderValue() : BigDecimal.ZERO);
        c.setMaxDiscountAmount(req.maxDiscountAmount());
        c.setUsageLimit(req.usageLimit());
        c.setPerCustomerLimit(req.perCustomerLimit() != null ? req.perCustomerLimit() : 1);
        c.setStartsAt(req.startsAt());
        c.setExpiresAt(req.expiresAt());
        c.setActive(req.active() == null || req.active());
    }

    private CouponDto toDto(Coupon c) {
        return new CouponDto(
                c.getId(), c.getCode(), c.getDescription(), c.getDiscountType(),
                c.getDiscountValue(), c.getMinOrderValue(), c.getMaxDiscountAmount(),
                c.getUsageLimit(), c.getPerCustomerLimit(), c.getUsedCount(),
                c.getStartsAt(), c.getExpiresAt(), c.isActive(), c.getCreatedAt()
        );
    }

    public record CouponEvaluation(Coupon coupon, String code, BigDecimal discountAmount) {}

    public record CouponRequest(
            @NotBlank @Size(max = 60) String code,
            @Size(max = 255) String description,
            @NotBlank String discountType,
            @NotNull @DecimalMin("0.01") BigDecimal discountValue,
            @DecimalMin("0.00") BigDecimal minOrderValue,
            @DecimalMin("0.01") BigDecimal maxDiscountAmount,
            @Min(1) Integer usageLimit,
            @Min(1) Integer perCustomerLimit,
            @NotNull Instant startsAt,
            @NotNull Instant expiresAt,
            Boolean active
    ) {}

    public record CouponDto(
            Long id,
            String code,
            String description,
            String discountType,
            BigDecimal discountValue,
            BigDecimal minOrderValue,
            BigDecimal maxDiscountAmount,
            Integer usageLimit,
            int perCustomerLimit,
            int usedCount,
            Instant startsAt,
            Instant expiresAt,
            boolean active,
            Instant createdAt
    ) {}
}
