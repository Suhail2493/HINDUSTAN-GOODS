package com.store.coupon;

import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import com.store.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
public class CouponController {

    private final CouponService couponService;

    public CouponController(CouponService couponService) {
        this.couponService = couponService;
    }

    @PostMapping("/api/v1/coupons/validate")
    public ResponseEntity<ApiResponse<Map<String, Object>>> validate(
            @Valid @RequestBody ValidateCouponRequest request) {
        var user = SecurityUtils.currentUserOrNull();
        var eval = couponService.evaluateForOrder(request.code(), request.subtotal(), user != null ? user.getId() : null);
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "code", eval.code(),
                "discountAmount", eval.discountAmount()
        )));
    }

    @GetMapping("/api/v1/admin/coupons")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<PagedResponse<CouponService.CouponDto>>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(couponService.listAll(page, size)));
    }

    @PostMapping("/api/v1/admin/coupons")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<CouponService.CouponDto>> create(
            @Valid @RequestBody CouponService.CouponRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Coupon created", couponService.create(request)));
    }

    @PutMapping("/api/v1/admin/coupons/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<CouponService.CouponDto>> update(
            @PathVariable Long id,
            @Valid @RequestBody CouponService.CouponRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Coupon updated", couponService.update(id, request)));
    }

    @DeleteMapping("/api/v1/admin/coupons/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        couponService.delete(id);
        return ResponseEntity.ok(ApiResponse.okMessage("Coupon deleted"));
    }

    public record ValidateCouponRequest(
            @NotBlank String code,
            @NotNull @DecimalMin("0.01") BigDecimal subtotal
    ) {}
}
