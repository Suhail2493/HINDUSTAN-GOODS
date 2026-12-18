package com.store.admin;

import com.store.audit.AuditLogService;
import com.store.auth.AuthDtos;
import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import com.store.customer.CustomerService;
import com.store.customer.RoleName;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminCustomerController {

    private final CustomerService customerService;
    private final AuditLogService auditLogService;

    public AdminCustomerController(CustomerService customerService, AuditLogService auditLogService) {
        this.customerService = customerService;
        this.auditLogService = auditLogService;
    }

    @GetMapping("/customers")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CUSTOMER_SUPPORT', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<PagedResponse<AuthDtos.UserDto>>> listCustomers(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(ApiResponse.ok(customerService.searchCustomers(q, pageable)));
    }

    @GetMapping("/customers/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'CUSTOMER_SUPPORT', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<CustomerService.AdminCustomerDetailDto>> getCustomer(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.ok(customerService.getCustomerDetail(id)));
    }

    @PatchMapping("/customers/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<AuthDtos.UserDto>> toggleStatus(
            @PathVariable Long id,
            @RequestBody StatusUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Customer status updated",
                customerService.setAccountEnabled(id, request.enabled())));
    }

    @PutMapping("/customers/{id}/roles")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<AuthDtos.UserDto>> updateRoles(
            @PathVariable Long id,
            @Valid @RequestBody RolesUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Roles updated",
                customerService.updateRoles(id, request.roles())));
    }

    @GetMapping("/audit-logs")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<ApiResponse<PagedResponse<AuditLogService.AuditLogDto>>> listAuditLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        var pageable = PageRequest.of(page, Math.min(size, 100));
        return ResponseEntity.ok(ApiResponse.ok(auditLogService.list(entityType, action, pageable)));
    }

    public record StatusUpdateRequest(boolean enabled) {}

    public record RolesUpdateRequest(@NotEmpty Set<RoleName> roles) {}
}
