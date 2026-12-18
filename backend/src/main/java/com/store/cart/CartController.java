package com.store.cart;

import com.store.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<CartService.CartDto>> getCart(
            @RequestHeader(value = "X-Guest-Token", required = false) String guestToken) {
        return ResponseEntity.ok(ApiResponse.ok(cartService.getCart(guestToken)));
    }

    @PostMapping("/items")
    public ResponseEntity<ApiResponse<CartService.CartDto>> addItem(
            @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
            @Valid @RequestBody CartService.AddToCartRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Added to cart", cartService.addItem(guestToken, request)));
    }

    @PutMapping("/items/{itemId}")
    public ResponseEntity<ApiResponse<CartService.CartDto>> updateItem(
            @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
            @PathVariable Long itemId,
            @Valid @RequestBody CartService.UpdateCartItemRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Cart updated",
                cartService.updateQuantity(guestToken, itemId, request.quantity())));
    }

    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<ApiResponse<CartService.CartDto>> removeItem(
            @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
            @PathVariable Long itemId) {
        return ResponseEntity.ok(ApiResponse.ok("Item removed", cartService.removeItem(guestToken, itemId)));
    }

    @PostMapping("/coupon")
    public ResponseEntity<ApiResponse<CartService.CartDto>> applyCoupon(
            @RequestHeader(value = "X-Guest-Token", required = false) String guestToken,
            @RequestBody CartService.ApplyCouponRequest request) {
        return ResponseEntity.ok(ApiResponse.ok("Coupon updated",
                cartService.applyCoupon(guestToken, request.couponCode())));
    }

    @PostMapping("/merge")
    public ResponseEntity<ApiResponse<CartService.CartDto>> mergeGuestCart(
            @RequestHeader(value = "X-Guest-Token", required = false) String guestToken) {
        return ResponseEntity.ok(ApiResponse.ok("Cart merged", cartService.mergeGuestCart(guestToken)));
    }
}
