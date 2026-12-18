package com.store.inventory;

import com.store.common.ApiResponse;
import com.store.common.PagedResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/inventory")
public class AdminInventoryController {

    private final InventoryService inventoryService;

    public AdminInventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER', 'ORDER_MANAGER')")
    public ResponseEntity<ApiResponse<PagedResponse<InventoryService.InventoryDto>>> list(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(
                inventoryService.listInventory(q, PageRequest.of(page, Math.min(size, 100)))));
    }

    @GetMapping("/low-stock")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<PagedResponse<InventoryService.InventoryDto>>> lowStock(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(
                inventoryService.listLowStock(PageRequest.of(page, Math.min(size, 100)))));
    }

    @PatchMapping("/{id}/adjust")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<InventoryService.InventoryDto>> adjust(
            @PathVariable Long id,
            @Valid @RequestBody InventoryService.StockAdjustmentRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Stock updated", inventoryService.adjustStock(id, request)));
    }

    @GetMapping("/{id}/transactions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'INVENTORY_MANAGER')")
    public ResponseEntity<ApiResponse<PagedResponse<InventoryService.InventoryTxDto>>> transactions(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(
                inventoryService.listTransactions(id, PageRequest.of(page, Math.min(size, 100)))));
    }
}
