package com.store.customer;

import com.store.auth.AuthDtos;
import com.store.auth.AuthService;
import com.store.common.ApiResponse;
import com.store.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/account")
public class AccountController {

    private final CustomerService customerService;
    private final AuthService authService;

    public AccountController(CustomerService customerService, AuthService authService) {
        this.customerService = customerService;
        this.authService = authService;
    }

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<AuthDtos.UserDto>> getProfile() {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(customerService.getProfile(userId)));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<AuthDtos.UserDto>> updateProfile(
            @Valid @RequestBody CustomerService.UpdateProfileRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok("Profile updated",
                customerService.updateProfile(userId, request)));
    }

    @PutMapping("/password")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @Valid @RequestBody AuthDtos.ChangePasswordRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        authService.changePassword(userId, request);
        return ResponseEntity.ok(ApiResponse.okMessage("Password changed successfully"));
    }

    @GetMapping("/addresses")
    public ResponseEntity<ApiResponse<List<CustomerService.AddressDto>>> listAddresses() {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok(customerService.listAddresses(userId)));
    }

    @PostMapping("/addresses")
    public ResponseEntity<ApiResponse<CustomerService.AddressDto>> createAddress(
            @Valid @RequestBody CustomerService.AddressRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Address saved", customerService.createAddress(userId, request)));
    }

    @PutMapping("/addresses/{id}")
    public ResponseEntity<ApiResponse<CustomerService.AddressDto>> updateAddress(
            @PathVariable Long id,
            @Valid @RequestBody CustomerService.AddressRequest request) {
        Long userId = SecurityUtils.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.ok("Address updated",
                customerService.updateAddress(userId, id, request)));
    }

    @DeleteMapping("/addresses/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteAddress(@PathVariable Long id) {
        Long userId = SecurityUtils.requireCurrentUserId();
        customerService.deleteAddress(userId, id);
        return ResponseEntity.ok(ApiResponse.okMessage("Address deleted"));
    }
}
