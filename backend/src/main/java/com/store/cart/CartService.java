package com.store.cart;

import com.store.coupon.CouponService;
import com.store.exception.BadRequestException;
import com.store.exception.ResourceNotFoundException;
import com.store.inventory.InventoryService;
import com.store.product.*;
import com.store.security.SecurityUtils;
import com.store.shipping.ShippingConfigService;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class CartService {

    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductMediaRepository mediaRepository;
    private final InventoryService inventoryService;
    private final CouponService couponService;
    private final ShippingConfigService shippingConfigService;

    public CartService(CartRepository cartRepository,
                       ProductRepository productRepository,
                       ProductVariantRepository variantRepository,
                       ProductMediaRepository mediaRepository,
                       InventoryService inventoryService,
                       CouponService couponService,
                       ShippingConfigService shippingConfigService) {
        this.cartRepository = cartRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.mediaRepository = mediaRepository;
        this.inventoryService = inventoryService;
        this.couponService = couponService;
        this.shippingConfigService = shippingConfigService;
    }

    @Transactional
    public CartDto getCart(String guestToken) {
        Cart cart = resolveOrCreateCart(guestToken);
        return buildCartDto(cart);
    }

    @Transactional
    public CartDto addItem(String guestToken, AddToCartRequest request) {
        Cart cart = resolveOrCreateCart(guestToken);
        Product product = productRepository.findByIdAndArchivedFalse(request.productId())
                .filter(Product::isPublished)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));

        ProductVariant variant = resolveVariant(product, request.variantId());
        int availableStock = inventoryService.getSellableStock(product.getId(), variant != null ? variant.getId() : null);

        CartItem existing = cart.getItems().stream()
                .filter(i -> i.getProduct().getId().equals(product.getId())
                        && Objects.equals(i.getVariant() != null ? i.getVariant().getId() : null,
                                variant != null ? variant.getId() : null))
                .findFirst()
                .orElse(null);

        int desiredQty = (existing != null ? existing.getQuantity() : 0) + request.quantity();
        if (desiredQty > availableStock) {
            throw new BadRequestException("Requested quantity exceeds available stock (" + availableStock + ")");
        }

        if (existing != null) {
            existing.setQuantity(desiredQty);
        } else {
            CartItem item = new CartItem();
            item.setCart(cart);
            item.setProduct(product);
            item.setVariant(variant);
            item.setQuantity(request.quantity());
            cart.getItems().add(item);
        }
        cart = cartRepository.save(cart);
        return buildCartDto(cart);
    }

    @Transactional
    public CartDto updateQuantity(String guestToken, Long itemId, int quantity) {
        Cart cart = resolveOrCreateCart(guestToken);
        CartItem item = cart.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found"));

        if (quantity <= 0) {
            cart.getItems().remove(item);
        } else {
            Long variantId = item.getVariant() != null ? item.getVariant().getId() : null;
            int available = inventoryService.getSellableStock(item.getProduct().getId(), variantId);
            if (quantity > available) {
                throw new BadRequestException("Only " + available + " units available in stock");
            }
            item.setQuantity(quantity);
        }
        cart = cartRepository.save(cart);
        return buildCartDto(cart);
    }

    @Transactional
    public CartDto removeItem(String guestToken, Long itemId) {
        Cart cart = resolveOrCreateCart(guestToken);
        cart.getItems().removeIf(i -> i.getId().equals(itemId));
        cart = cartRepository.save(cart);
        return buildCartDto(cart);
    }

    @Transactional
    public CartDto applyCoupon(String guestToken, String couponCode) {
        Cart cart = resolveOrCreateCart(guestToken);
        if (couponCode == null || couponCode.isBlank()) {
            cart.setAppliedCouponCode(null);
            cartRepository.save(cart);
            return buildCartDto(cart);
        }
        CartDto preview = buildCartDto(cart);
        var user = SecurityUtils.currentUserOrNull();
        var eval = couponService.evaluateForOrder(
                couponCode, preview.saleSubtotal(), user != null ? user.getId() : null);
        cart.setAppliedCouponCode(eval.code());
        cartRepository.save(cart);
        return buildCartDto(cart);
    }

    @Transactional
    public CartDto mergeGuestCart(String guestToken) {
        Long userId = SecurityUtils.requireCurrentUserId();
        Cart userCart = cartRepository.findByUserId(userId).orElseGet(() -> {
            Cart c = new Cart();
            c.setUserId(userId);
            return cartRepository.save(c);
        });

        if (guestToken != null && !guestToken.isBlank()) {
            cartRepository.findByGuestToken(guestToken.trim()).ifPresent(guestCart -> {
                for (CartItem gi : guestCart.getItems()) {
                    Long variantId = gi.getVariant() != null ? gi.getVariant().getId() : null;
                    int available = inventoryService.getSellableStock(gi.getProduct().getId(), variantId);
                    CartItem match = userCart.getItems().stream()
                            .filter(ui -> ui.getProduct().getId().equals(gi.getProduct().getId())
                                    && Objects.equals(ui.getVariant() != null ? ui.getVariant().getId() : null, variantId))
                            .findFirst().orElse(null);
                    if (match != null) {
                        match.setQuantity(Math.min(available, match.getQuantity() + gi.getQuantity()));
                    } else if (available > 0) {
                        CartItem copy = new CartItem();
                        copy.setCart(userCart);
                        copy.setProduct(gi.getProduct());
                        copy.setVariant(gi.getVariant());
                        copy.setQuantity(Math.min(available, gi.getQuantity()));
                        userCart.getItems().add(copy);
                    }
                }
                if (userCart.getAppliedCouponCode() == null && guestCart.getAppliedCouponCode() != null) {
                    userCart.setAppliedCouponCode(guestCart.getAppliedCouponCode());
                }
                cartRepository.delete(guestCart);
            });
        }
        return buildCartDto(cartRepository.save(userCart));
    }

    @Transactional
    public void clearUserCart(Long userId) {
        cartRepository.findByUserId(userId).ifPresent(cart -> {
            cart.getItems().clear();
            cart.setAppliedCouponCode(null);
            cartRepository.save(cart);
        });
    }

    public Cart resolveOrCreateCart(String guestToken) {
        var user = SecurityUtils.currentUserOrNull();
        if (user != null) {
            return cartRepository.findByUserId(user.getId()).orElseGet(() -> {
                Cart c = new Cart();
                c.setUserId(user.getId());
                return cartRepository.save(c);
            });
        }
        if (guestToken == null || guestToken.isBlank()) {
            throw new BadRequestException("Guest cart token (X-Guest-Token) or authentication is required");
        }
        return cartRepository.findByGuestToken(guestToken.trim()).orElseGet(() -> {
            Cart c = new Cart();
            c.setGuestToken(guestToken.trim());
            return cartRepository.save(c);
        });
    }

    private ProductVariant resolveVariant(Product product, Long variantId) {
        if (variantId == null) {
            if (!product.getVariants().isEmpty()) {
                throw new BadRequestException("Please select a product variant before adding to cart");
            }
            return null;
        }
        return variantRepository.findByIdAndProductId(variantId, product.getId())
                .filter(ProductVariant::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Selected variant is unavailable"));
    }

    public CartDto buildCartDto(Cart cart) {
        List<CartItemDto> itemDtos = new ArrayList<>();
        BigDecimal regularSubtotal = BigDecimal.ZERO;
        BigDecimal saleSubtotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        int totalItems = 0;

        for (CartItem item : cart.getItems()) {
            Product p = item.getProduct();
            ProductVariant v = item.getVariant();
            BigDecimal unitReg = v != null ? v.resolveRegularPrice(p) : p.getRegularPrice();
            BigDecimal unitSale = v != null ? v.resolveEffectivePrice(p) : p.getEffectivePrice();
            BigDecimal qty = BigDecimal.valueOf(item.getQuantity());
            BigDecimal lineReg = unitReg.multiply(qty);
            BigDecimal lineSale = unitSale.multiply(qty);

            regularSubtotal = regularSubtotal.add(lineReg);
            saleSubtotal = saleSubtotal.add(lineSale);
            totalItems += item.getQuantity();

            if (p.getTaxRate() != null && p.getTaxRate().compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal lineTax = lineSale.multiply(p.getTaxRate())
                        .divide(BigDecimal.valueOf(100).add(p.getTaxRate()), 2, RoundingMode.HALF_UP);
                taxTotal = taxTotal.add(lineTax);
            }

            Long variantId = v != null ? v.getId() : null;
            int stock = inventoryService.getSellableStock(p.getId(), variantId);

            String imageUrl = mediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(p.getId())
                    .stream()
                    .filter(m -> "IMAGE".equals(m.getMediaType()))
                    .sorted(Comparator.comparing((ProductMedia m) -> variantId != null && m.getVariant() != null && variantId.equals(m.getVariant().getId()) ? 0 : 1)
                            .thenComparing(m -> m.isPrimary() ? 0 : 1))
                    .map(m -> m.getThumbnailUrl() != null ? m.getThumbnailUrl() : m.getPublicUrl())
                    .findFirst()
                    .orElse(null);

            itemDtos.add(new CartItemDto(
                    item.getId(),
                    p.getId(),
                    p.getName(),
                    p.getSlug(),
                    variantId,
                    v != null ? v.getVariantName() : null,
                    v != null ? v.getSku() : p.getSku(),
                    imageUrl,
                    item.getQuantity(),
                    stock,
                    unitReg,
                    unitSale,
                    lineSale
            ));
        }

        BigDecimal productDiscount = regularSubtotal.subtract(saleSubtotal).max(BigDecimal.ZERO);
        BigDecimal couponDiscount = BigDecimal.ZERO;
        String appliedCoupon = cart.getAppliedCouponCode();

        if (appliedCoupon != null && !appliedCoupon.isBlank() && saleSubtotal.compareTo(BigDecimal.ZERO) > 0) {
            try {
                var user = SecurityUtils.currentUserOrNull();
                var eval = couponService.evaluateForOrder(
                        appliedCoupon, saleSubtotal, user != null ? user.getId() : null);
                couponDiscount = eval.discountAmount();
                appliedCoupon = eval.code();
            } catch (BadRequestException ex) {
                appliedCoupon = null;
            }
        }

        BigDecimal afterCoupon = saleSubtotal.subtract(couponDiscount).max(BigDecimal.ZERO);
        BigDecimal shipping = shippingConfigService.calculateShipping(afterCoupon);
        BigDecimal totalPayable = afterCoupon.add(shipping).setScale(2, RoundingMode.HALF_UP);

        return new CartDto(
                cart.getId(),
                itemDtos,
                totalItems,
                regularSubtotal.setScale(2, RoundingMode.HALF_UP),
                saleSubtotal.setScale(2, RoundingMode.HALF_UP),
                productDiscount.setScale(2, RoundingMode.HALF_UP),
                appliedCoupon,
                couponDiscount.setScale(2, RoundingMode.HALF_UP),
                shipping,
                taxTotal.setScale(2, RoundingMode.HALF_UP),
                totalPayable,
                "PREPAID_ONLY"
        );
    }

    public record AddToCartRequest(
            @NotNull Long productId,
            Long variantId,
            @Min(1) int quantity
    ) {}

    public record UpdateCartItemRequest(
            @Min(0) int quantity
    ) {}

    public record ApplyCouponRequest(String couponCode) {}

    public record CartItemDto(
            Long id,
            Long productId,
            String productName,
            String productSlug,
            Long variantId,
            String variantName,
            String sku,
            String thumbnailUrl,
            int quantity,
            int availableStock,
            BigDecimal unitRegularPrice,
            BigDecimal unitSalePrice,
            BigDecimal lineTotal
    ) {}

    public record CartDto(
            Long id,
            List<CartItemDto> items,
            int totalItems,
            BigDecimal regularSubtotal,
            BigDecimal saleSubtotal,
            BigDecimal productDiscount,
            String appliedCouponCode,
            BigDecimal couponDiscount,
            BigDecimal shippingAmount,
            BigDecimal includedTaxAmount,
            BigDecimal totalPayable,
            String paymentMode
    ) {}
}
