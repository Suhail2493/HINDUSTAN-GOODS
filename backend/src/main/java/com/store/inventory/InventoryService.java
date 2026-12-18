package com.store.inventory;

import com.store.audit.AuditLogService;
import com.store.common.PagedResponse;
import com.store.exception.BadRequestException;
import com.store.exception.ResourceNotFoundException;
import com.store.product.Product;
import com.store.product.ProductVariant;
import com.store.security.SecurityUtils;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final AuditLogService auditLogService;

    public InventoryService(InventoryRepository inventoryRepository,
                            InventoryTransactionRepository transactionRepository,
                            AuditLogService auditLogService) {
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public Inventory initializeInventory(Product product, ProductVariant variant, String sku,
                                         int initialStock, int lowStockThreshold) {
        Inventory inv = new Inventory();
        inv.setProduct(product);
        inv.setVariant(variant);
        inv.setSku(sku);
        inv.setQuantityAvailable(Math.max(0, initialStock));
        inv.setQuantityReserved(0);
        inv.setLowStockThreshold(Math.max(0, lowStockThreshold));
        inv = inventoryRepository.save(inv);

        if (initialStock > 0) {
            recordTransaction(inv, "INITIAL_STOCK", initialStock, "PRODUCT",
                    product.getId().toString(), "Initial stock allocation");
        }
        return inv;
    }

    @Transactional(readOnly = true)
    public int getSellableStock(Long productId, Long variantId) {
        if (variantId != null) {
            return inventoryRepository.findByVariantId(variantId)
                    .map(Inventory::getSellableQuantity)
                    .orElse(0);
        }
        List<Inventory> entries = inventoryRepository.findByProductId(productId);
        return entries.stream().mapToInt(Inventory::getSellableQuantity).sum();
    }

    @Transactional
    public InventoryDto adjustStock(Long inventoryId, StockAdjustmentRequest request) {
        Inventory inv = inventoryRepository.findById(inventoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory record not found"));

        int newAvailable = inv.getQuantityAvailable() + request.quantityDelta();
        if (newAvailable < inv.getQuantityReserved()) {
            throw new BadRequestException("Cannot reduce stock below currently reserved quantity ("
                    + inv.getQuantityReserved() + ")");
        }

        inv.setQuantityAvailable(newAvailable);
        if (request.lowStockThreshold() != null) {
            inv.setLowStockThreshold(request.lowStockThreshold());
        }
        inv = inventoryRepository.save(inv);

        recordTransaction(inv, "MANUAL_ADJUSTMENT", request.quantityDelta(),
                "ADMIN", inv.getId().toString(),
                request.notes() != null ? request.notes() : "Manual stock adjustment");

        auditLogService.record("INVENTORY_ADJUSTED", "Inventory", inv.getId().toString(),
                Map.of("sku", inv.getSku(), "delta", request.quantityDelta(), "newAvailable", newAvailable));

        return toDto(inv);
    }

    @Transactional
    public void reserveStock(Long productId, Long variantId, int quantity, String orderNumber) {
        if (quantity <= 0) {
            throw new BadRequestException("Quantity must be positive");
        }
        Inventory inv = lockInventory(productId, variantId);
        if (inv.getSellableQuantity() < quantity) {
            throw new BadRequestException("Insufficient stock for SKU " + inv.getSku()
                    + ". Available: " + inv.getSellableQuantity());
        }
        inv.setQuantityReserved(inv.getQuantityReserved() + quantity);
        inventoryRepository.save(inv);

        recordTransaction(inv, "RESERVE", -quantity, "ORDER", orderNumber,
                "Reserved stock during prepaid checkout");
    }

    @Transactional
    public void releaseReservedStock(Long productId, Long variantId, int quantity, String orderNumber, String reason) {
        if (quantity <= 0) {
            return;
        }
        Inventory inv = lockInventory(productId, variantId);
        int releaseQty = Math.min(inv.getQuantityReserved(), quantity);
        if (releaseQty > 0) {
            inv.setQuantityReserved(inv.getQuantityReserved() - releaseQty);
            inventoryRepository.save(inv);
            recordTransaction(inv, "RELEASE_RESERVATION", releaseQty, "ORDER", orderNumber, reason);
        }
    }

    @Transactional
    public void confirmReservedDeduction(Long productId, Long variantId, int quantity, String orderNumber) {
        if (quantity <= 0) {
            return;
        }
        Inventory inv = lockInventory(productId, variantId);
        int reservedDeduction = Math.min(inv.getQuantityReserved(), quantity);
        inv.setQuantityReserved(inv.getQuantityReserved() - reservedDeduction);
        inv.setQuantityAvailable(Math.max(0, inv.getQuantityAvailable() - quantity));
        inventoryRepository.save(inv);

        recordTransaction(inv, "ORDER_CONFIRMED_DEDUCTION", -quantity, "ORDER", orderNumber,
                "Stock deducted on verified prepaid payment");
    }

    @Transactional
    public void restockAfterReturnOrCancel(Long productId, Long variantId, int quantity, String orderNumber, String reason) {
        if (quantity <= 0) {
            return;
        }
        Inventory inv = lockInventory(productId, variantId);
        inv.setQuantityAvailable(inv.getQuantityAvailable() + quantity);
        inventoryRepository.save(inv);
        recordTransaction(inv, "RESTOCK", quantity, "ORDER", orderNumber, reason);
    }

    @Transactional(readOnly = true)
    public PagedResponse<InventoryDto> listInventory(String query, Pageable pageable) {
        Page<InventoryDto> page = inventoryRepository.searchInventory(query, pageable)
                .map(this::toDto);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PagedResponse<InventoryDto> listLowStock(Pageable pageable) {
        Page<InventoryDto> page = inventoryRepository.findLowStockItems(pageable)
                .map(this::toDto);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PagedResponse<InventoryTxDto> listTransactions(Long inventoryId, Pageable pageable) {
        Page<InventoryTxDto> page = transactionRepository
                .findByInventoryIdOrderByCreatedAtDesc(inventoryId, pageable)
                .map(tx -> new InventoryTxDto(
                        tx.getId(),
                        tx.getTransactionType(),
                        tx.getQuantityDelta(),
                        tx.getReferenceType(),
                        tx.getReferenceId(),
                        tx.getNotes(),
                        tx.getCreatedBy(),
                        tx.getCreatedAt()
                ));
        return PagedResponse.from(page);
    }

    private Inventory lockInventory(Long productId, Long variantId) {
        if (variantId != null) {
            return inventoryRepository.findForUpdateByVariantId(variantId)
                    .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for variant " + variantId));
        }
        return inventoryRepository.findForUpdateByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory not found for product " + productId));
    }

    private void recordTransaction(Inventory inv, String type, int delta,
                                   String refType, String refId, String notes) {
        InventoryTransaction tx = new InventoryTransaction();
        tx.setInventory(inv);
        tx.setTransactionType(type);
        tx.setQuantityDelta(delta);
        tx.setReferenceType(refType);
        tx.setReferenceId(refId);
        tx.setNotes(notes);
        var current = SecurityUtils.currentUserOrNull();
        if (current != null) {
            tx.setCreatedBy(current.getId());
        }
        transactionRepository.save(tx);
    }

    private InventoryDto toDto(Inventory i) {
        return new InventoryDto(
                i.getId(),
                i.getProduct().getId(),
                i.getProduct().getName(),
                i.getVariant() != null ? i.getVariant().getId() : null,
                i.getVariant() != null ? i.getVariant().getVariantName() : null,
                i.getSku(),
                i.getQuantityAvailable(),
                i.getQuantityReserved(),
                i.getSellableQuantity(),
                i.getLowStockThreshold(),
                i.isLowStock(),
                i.getSellableQuantity() == 0,
                i.getUpdatedAt()
        );
    }

    public record StockAdjustmentRequest(
            @NotNull Integer quantityDelta,
            @Min(0) Integer lowStockThreshold,
            String notes
    ) {}

    public record InventoryDto(
            Long id,
            Long productId,
            String productName,
            Long variantId,
            String variantName,
            String sku,
            int quantityAvailable,
            int quantityReserved,
            int sellableQuantity,
            int lowStockThreshold,
            boolean lowStock,
            boolean outOfStock,
            Instant updatedAt
    ) {}

    public record InventoryTxDto(
            Long id,
            String transactionType,
            int quantityDelta,
            String referenceType,
            String referenceId,
            String notes,
            Long createdBy,
            Instant createdAt
    ) {}
}
