package com.store.shipping;

import com.store.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
public class ShippingController {

    private final ShippingConfigService shippingConfigService;

    public ShippingController(ShippingConfigService shippingConfigService) {
        this.shippingConfigService = shippingConfigService;
    }

    @GetMapping("/api/v1/shipping/config")
    public ResponseEntity<ApiResponse<ShippingConfigService.ShippingConfigDto>> getPublicConfig() {
        return ResponseEntity.ok(ApiResponse.ok(shippingConfigService.getConfig()));
    }

    @PutMapping("/api/v1/admin/shipping/config")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<ShippingConfigService.ShippingConfigDto>> updateConfig(
            @Valid @RequestBody ShippingConfigService.ShippingConfigRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Shipping configuration updated",
                shippingConfigService.updateConfig(request)));
    }
}
