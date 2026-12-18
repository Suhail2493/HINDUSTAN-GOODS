package com.store.payment;

import com.store.audit.AuditLogService;
import com.store.cart.Cart;
import com.store.cart.CartItem;
import com.store.cart.CartRepository;
import com.store.cart.CartService;
import com.store.config.AppProperties;
import com.store.coupon.CouponService;
import com.store.customer.Address;
import com.store.customer.AddressRepository;
import com.store.customer.User;
import com.store.customer.UserRepository;
import com.store.exception.BadRequestException;
import com.store.exception.PaymentException;
import com.store.exception.ResourceNotFoundException;
import com.store.inventory.InventoryService;
import com.store.notification.NotificationService;
import com.store.order.*;
import com.store.product.*;
import com.store.shipping.ShippingConfigService;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class CheckoutAndPaymentService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutAndPaymentService.class);

    private final UserRepository userRepository;
    private final AddressRepository addressRepository;
    private final CartRepository cartRepository;
    private final CartService cartService;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductMediaRepository mediaRepository;
    private final InventoryService inventoryService;
    private final CouponService couponService;
    private final ShippingConfigService shippingConfigService;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final RazorpayGatewayClient razorpayGatewayClient;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final OrderMapper orderMapper;
    private final AppProperties appProperties;

    public CheckoutAndPaymentService(UserRepository userRepository,
                                     AddressRepository addressRepository,
                                     CartRepository cartRepository,
                                     CartService cartService,
                                     ProductRepository productRepository,
                                     ProductVariantRepository variantRepository,
                                     ProductMediaRepository mediaRepository,
                                     InventoryService inventoryService,
                                     CouponService couponService,
                                     ShippingConfigService shippingConfigService,
                                     OrderRepository orderRepository,
                                     PaymentRepository paymentRepository,
                                     PaymentWebhookEventRepository webhookEventRepository,
                                     RazorpayGatewayClient razorpayGatewayClient,
                                     NotificationService notificationService,
                                     AuditLogService auditLogService,
                                     OrderMapper orderMapper,
                                     AppProperties appProperties) {
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.cartRepository = cartRepository;
        this.cartService = cartService;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.mediaRepository = mediaRepository;
        this.inventoryService = inventoryService;
        this.couponService = couponService;
        this.shippingConfigService = shippingConfigService;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.razorpayGatewayClient = razorpayGatewayClient;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.orderMapper = orderMapper;
        this.appProperties = appProperties;
    }

    @Transactional
    public CheckoutDtos.CheckoutOrderResponse createPrepaidOrder(Long userId,
                                                                 CheckoutDtos.CreateCheckoutOrderRequest req) {
        enforcePrepaidOnly(req.paymentMethod());

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (!user.isEnabled()) {
            throw new BadRequestException("Account is disabled");
        }

        ShippingAddressSnapshot addr = resolveShippingAddress(userId, req);
        List<LineCandidate> lines = resolveLineCandidates(userId, req.buyNowItem());
        if (lines.isEmpty()) {
            throw new BadRequestException("Your cart is empty");
        }

        String orderNumber = generateOrderNumber();

        BigDecimal regularSubtotal = BigDecimal.ZERO;
        BigDecimal saleSubtotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;

        Order order = new Order();
        order.setOrderNumber(orderNumber);
        order.setUser(user);
        order.setOrderStatus(OrderStatus.PENDING_PAYMENT);
        order.setPaymentStatus(PaymentStatus.CREATED);
        order.setCurrency("INR");
        order.setShippingFullName(addr.fullName());
        order.setShippingPhone(addr.phone());
        order.setShippingLine1(addr.line1());
        order.setShippingLine2(addr.line2());
        order.setShippingCity(addr.city());
        order.setShippingState(addr.state());
        order.setShippingPostalCode(addr.postalCode());
        order.setShippingCountry(addr.country());
        order.setCustomerNotes(req.customerNotes());
        order.setStockReservedUntil(Instant.now()
                .plus(appProperties.getInventory().getReservationTimeoutMinutes(), ChronoUnit.MINUTES));
        order.setStockReleased(false);

        for (LineCandidate line : lines) {
            Product p = line.product();
            ProductVariant v = line.variant();
            Long variantId = v != null ? v.getId() : null;

            // Transactional pessimistic lock & stock reservation
            inventoryService.reserveStock(p.getId(), variantId, line.quantity(), orderNumber);

            BigDecimal unitReg = v != null ? v.resolveRegularPrice(p) : p.getRegularPrice();
            BigDecimal unitSale = v != null ? v.resolveEffectivePrice(p) : p.getEffectivePrice();
            BigDecimal qty = BigDecimal.valueOf(line.quantity());
            BigDecimal lineReg = unitReg.multiply(qty);
            BigDecimal lineSale = unitSale.multiply(qty);

            regularSubtotal = regularSubtotal.add(lineReg);
            saleSubtotal = saleSubtotal.add(lineSale);

            BigDecimal lineTax = BigDecimal.ZERO;
            if (p.getTaxRate() != null && p.getTaxRate().compareTo(BigDecimal.ZERO) > 0) {
                lineTax = lineSale.multiply(p.getTaxRate())
                        .divide(BigDecimal.valueOf(100).add(p.getTaxRate()), 2, RoundingMode.HALF_UP);
                taxTotal = taxTotal.add(lineTax);
            }

            String thumb = mediaRepository.findByProductIdOrderByDisplayOrderAscIdAsc(p.getId())
                    .stream()
                    .filter(m -> "IMAGE".equals(m.getMediaType()))
                    .sorted(Comparator.comparing((ProductMedia m) -> m.isPrimary() ? 0 : 1))
                    .map(m -> m.getThumbnailUrl() != null ? m.getThumbnailUrl() : m.getPublicUrl())
                    .findFirst().orElse(null);

            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProduct(p);
            item.setVariant(v);
            item.setSku(v != null ? v.getSku() : p.getSku());
            item.setProductName(p.getName());
            item.setVariantName(v != null ? v.getVariantName() : null);
            item.setThumbnailUrl(thumb);
            item.setQuantity(line.quantity());
            item.setUnitRegularPrice(unitReg);
            item.setUnitSalePrice(unitSale);
            item.setTaxAmount(lineTax);
            item.setLineTotal(lineSale.setScale(2, RoundingMode.HALF_UP));
            order.getItems().add(item);
        }

        BigDecimal productDiscount = regularSubtotal.subtract(saleSubtotal).max(BigDecimal.ZERO);
        String couponCodeToApply = req.couponCode();
        if ((couponCodeToApply == null || couponCodeToApply.isBlank()) && req.buyNowItem() == null) {
            couponCodeToApply = cartRepository.findByUserId(userId)
                    .map(Cart::getAppliedCouponCode)
                    .orElse(null);
        }

        CouponService.CouponEvaluation couponEval = couponService.evaluateForOrder(
                couponCodeToApply, saleSubtotal, userId);

        BigDecimal afterCoupon = saleSubtotal.subtract(couponEval.discountAmount()).max(BigDecimal.ZERO);
        BigDecimal shippingAmount = shippingConfigService.calculateShipping(afterCoupon);
        BigDecimal totalAmount = afterCoupon.add(shippingAmount).setScale(2, RoundingMode.HALF_UP);

        if (totalAmount.compareTo(BigDecimal.ONE) < 0) {
            throw new BadRequestException("Payable order amount must be at least ₹1.00 for online payment");
        }

        order.setSubtotalAmount(regularSubtotal.setScale(2, RoundingMode.HALF_UP));
        order.setProductDiscountAmount(productDiscount.setScale(2, RoundingMode.HALF_UP));
        order.setCouponCode(couponEval.code());
        order.setCouponDiscountAmount(couponEval.discountAmount());
        order.setShippingAmount(shippingAmount);
        order.setTaxAmount(taxTotal.setScale(2, RoundingMode.HALF_UP));
        order.setTotalAmount(totalAmount);

        order = orderRepository.save(order);

        long amountPaise = totalAmount.multiply(BigDecimal.valueOf(100)).longValueExact();
        String rzpOrderId = razorpayGatewayClient.createRazorpayOrder(order.getOrderNumber(), amountPaise, order.getCurrency());

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setGateway("RAZORPAY");
        payment.setGatewayOrderId(rzpOrderId);
        payment.setAmount(totalAmount);
        payment.setCurrency(order.getCurrency());
        payment.setStatus(PaymentStatus.CREATED);
        payment.setIdempotencyKey(orderNumber + ":" + rzpOrderId);
        paymentRepository.save(payment);

        return new CheckoutDtos.CheckoutOrderResponse(
                order.getOrderNumber(),
                rzpOrderId,
                appProperties.getRazorpay().getKeyId(),
                amountPaise,
                totalAmount,
                order.getCurrency(),
                order.getShippingFullName(),
                user.getEmail(),
                order.getShippingPhone(),
                "PREPAID_ONLY"
        );
    }

    @Transactional
    public OrderDtos.OrderDetailDto verifyAndConfirmPayment(Long userId, CheckoutDtos.VerifyPaymentRequest req) {
        Order order = orderRepository.findByOrderNumberAndUserId(req.orderNumber().trim(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        Payment payment = paymentRepository.findByGatewayOrderId(req.razorpayOrderId().trim())
                .filter(p -> p.getOrder().getId().equals(order.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found for order"));

        // Verify signature strictly on backend
        boolean validSignature = RazorpaySignatureUtils.verifyPaymentSignature(
                req.razorpayOrderId().trim(),
                req.razorpayPaymentId().trim(),
                req.razorpaySignature().trim(),
                appProperties.getRazorpay().getKeySecret()
        );
        if (!validSignature) {
            throw new PaymentException("Invalid Razorpay payment signature. Order cannot be confirmed.");
        }

        // Idempotent confirmation if already paid
        if (payment.getStatus() == PaymentStatus.PAID && order.getPaymentStatus() == PaymentStatus.PAID) {
            return orderMapper.toDetail(order);
        }

        finalizePaidOrder(order, payment, req.razorpayPaymentId().trim(),
                req.razorpaySignature().trim(), req.methodDetail());
        return orderMapper.toDetail(order);
    }

    @Transactional
    public OrderDtos.OrderDetailDto markPaymentFailed(Long userId, CheckoutDtos.FailPaymentRequest req) {
        Order order = orderRepository.findByOrderNumberAndUserId(req.orderNumber().trim(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (order.getPaymentStatus() == PaymentStatus.PAID) {
            return orderMapper.toDetail(order);
        }

        Payment payment = paymentRepository.findByGatewayOrderId(req.razorpayOrderId().trim())
                .filter(p -> p.getOrder().getId().equals(order.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found"));

        if (payment.getStatus() != PaymentStatus.PAID) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureCode(req.failureCode());
            payment.setFailureDescription(req.failureDescription());
            paymentRepository.save(payment);

            order.setPaymentStatus(PaymentStatus.FAILED);
            orderRepository.save(order);

            notificationService.sendPaymentFailureEmail(
                    order.getUser().getEmail(), order.getOrderNumber(), req.failureDescription());
        }

        return orderMapper.toDetail(order);
    }

    @Transactional
    public CheckoutDtos.CheckoutOrderResponse retryPayment(Long userId, String orderNumber) {
        Order order = orderRepository.findByOrderNumberAndUserId(orderNumber.trim(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        if (order.getPaymentStatus() == PaymentStatus.PAID) {
            throw new BadRequestException("This order has already been paid");
        }
        if (order.getOrderStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Cancelled orders cannot be paid");
        }

        // Re-reserve stock if the prior reservation expired and was released
        if (order.isStockReleased()) {
            for (OrderItem item : order.getItems()) {
                Long variantId = item.getVariant() != null ? item.getVariant().getId() : null;
                inventoryService.reserveStock(item.getProduct().getId(), variantId, item.getQuantity(), order.getOrderNumber());
            }
            order.setStockReleased(false);
        }

        order.setOrderStatus(OrderStatus.PENDING_PAYMENT);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setStockReservedUntil(Instant.now()
                .plus(appProperties.getInventory().getReservationTimeoutMinutes(), ChronoUnit.MINUTES));
        orderRepository.save(order);

        long amountPaise = order.getTotalAmount().multiply(BigDecimal.valueOf(100)).longValueExact();
        String newRzpOrderId = razorpayGatewayClient.createRazorpayOrder(
                order.getOrderNumber(), amountPaise, order.getCurrency());

        Payment retryPayment = new Payment();
        retryPayment.setOrder(order);
        retryPayment.setGateway("RAZORPAY");
        retryPayment.setGatewayOrderId(newRzpOrderId);
        retryPayment.setAmount(order.getTotalAmount());
        retryPayment.setCurrency(order.getCurrency());
        retryPayment.setStatus(PaymentStatus.CREATED);
        retryPayment.setIdempotencyKey(order.getOrderNumber() + ":" + newRzpOrderId);
        paymentRepository.save(retryPayment);

        return new CheckoutDtos.CheckoutOrderResponse(
                order.getOrderNumber(),
                newRzpOrderId,
                appProperties.getRazorpay().getKeyId(),
                amountPaise,
                order.getTotalAmount(),
                order.getCurrency(),
                order.getShippingFullName(),
                order.getUser().getEmail(),
                order.getShippingPhone(),
                "PREPAID_ONLY"
        );
    }

    @Transactional
    public void handleWebhook(String rawPayload, String signatureHeader, String eventIdHeader) {
        if (!RazorpaySignatureUtils.verifyWebhookSignature(
                rawPayload, signatureHeader, appProperties.getRazorpay().getWebhookSecret())) {
            throw new PaymentException("Invalid Razorpay webhook signature");
        }

        JSONObject root = new JSONObject(rawPayload);
        String eventType = root.optString("event", "unknown");
        String eventId = (eventIdHeader != null && !eventIdHeader.isBlank())
                ? eventIdHeader.trim()
                : RazorpaySignatureUtils.sha256Hex(rawPayload);

        if (webhookEventRepository.existsByEventId(eventId)) {
            log.debug("Ignoring duplicate Razorpay webhook eventId={}", eventId);
            return;
        }

        PaymentWebhookEvent webhookRecord = new PaymentWebhookEvent();
        webhookRecord.setEventId(eventId);
        webhookRecord.setEventType(eventType);
        webhookRecord.setPayloadHash(RazorpaySignatureUtils.sha256Hex(rawPayload));
        webhookRecord.setRawPayload(rawPayload);

        try {
            JSONObject payloadObj = root.optJSONObject("payload");
            JSONObject paymentEntity = payloadObj != null && payloadObj.has("payment")
                    ? payloadObj.getJSONObject("payment").optJSONObject("entity")
                    : null;

            String gatewayOrderId = paymentEntity != null ? paymentEntity.optString("order_id", null) : null;
            String gatewayPaymentId = paymentEntity != null ? paymentEntity.optString("id", null) : null;
            String methodDetail = paymentEntity != null ? paymentEntity.optString("method", null) : null;

            webhookRecord.setGatewayOrderId(gatewayOrderId);
            webhookRecord.setGatewayPaymentId(gatewayPaymentId);

            if (("payment.captured".equals(eventType) || "order.paid".equals(eventType))
                    && gatewayOrderId != null) {
                paymentRepository.findByGatewayOrderId(gatewayOrderId).ifPresent(payment -> {
                    if (payment.getStatus() != PaymentStatus.PAID) {
                        finalizePaidOrder(payment.getOrder(), payment, gatewayPaymentId,
                                "WEBHOOK_VERIFIED", methodDetail);
                    }
                });
            } else if ("payment.failed".equals(eventType) && gatewayOrderId != null) {
                paymentRepository.findByGatewayOrderId(gatewayOrderId).ifPresent(payment -> {
                    if (payment.getStatus() != PaymentStatus.PAID) {
                        payment.setStatus(PaymentStatus.FAILED);
                        payment.setGatewayPaymentId(gatewayPaymentId);
                        payment.setFailureCode(paymentEntity.optString("error_code", "PAYMENT_FAILED"));
                        payment.setFailureDescription(paymentEntity.optString("error_description", "Payment failed"));
                        paymentRepository.save(payment);

                        Order order = payment.getOrder();
                        order.setPaymentStatus(PaymentStatus.FAILED);
                        orderRepository.save(order);
                    }
                });
            }

            webhookRecord.setProcessed(true);
            webhookRecord.setProcessedAt(Instant.now());
        } catch (Exception ex) {
            webhookRecord.setProcessed(false);
            webhookRecord.setProcessingError(ex.getMessage());
            log.error("Error processing webhook eventId={}: {}", eventId, ex.getMessage());
        }
        webhookEventRepository.save(webhookRecord);
    }

    private void finalizePaidOrder(Order order, Payment payment, String gatewayPaymentId,
                                   String signature, String methodDetail) {
        if (order.isStockReleased()) {
            // Re-reserve stock before deducting if customer paid right around expiry
            for (OrderItem item : order.getItems()) {
                Long variantId = item.getVariant() != null ? item.getVariant().getId() : null;
                inventoryService.reserveStock(item.getProduct().getId(), variantId, item.getQuantity(), order.getOrderNumber());
            }
            order.setStockReleased(false);
        }

        payment.setGatewayPaymentId(gatewayPaymentId);
        payment.setGatewaySignature(signature);
        payment.setMethodDetail(methodDetail);
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(Instant.now());
        paymentRepository.save(payment);

        order.setPaymentStatus(PaymentStatus.PAID);
        order.setOrderStatus(OrderStatus.CONFIRMED);
        order.setConfirmedAt(Instant.now());
        orderRepository.save(order);

        for (OrderItem item : order.getItems()) {
            Long variantId = item.getVariant() != null ? item.getVariant().getId() : null;
            inventoryService.confirmReservedDeduction(
                    item.getProduct().getId(), variantId, item.getQuantity(), order.getOrderNumber());
            Product p = item.getProduct();
            p.setTotalSold(p.getTotalSold() + item.getQuantity());
            productRepository.save(p);
        }

        if (order.getCouponCode() != null && !order.getCouponCode().isBlank()) {
            try {
                BigDecimal saleSub = order.getSubtotalAmount()
                        .subtract(order.getProductDiscountAmount())
                        .max(BigDecimal.ZERO);
                var eval = couponService.evaluateForOrder(
                        order.getCouponCode(), saleSub, order.getUser().getId());
                couponService.recordUsage(eval.coupon(), order.getUser().getId(),
                        order.getId(), order.getCouponDiscountAmount());
            } catch (Exception ignored) {
            }
        }

        cartService.clearUserCart(order.getUser().getId());
        auditLogService.record("PAYMENT_VERIFIED_ORDER_CONFIRMED", "Order", order.getOrderNumber(),
                Map.of("paymentId", gatewayPaymentId, "amount", order.getTotalAmount()));

        String formattedTotal = "₹" + order.getTotalAmount();
        notificationService.sendOrderConfirmationEmail(
                order.getUser().getEmail(), order.getUser().getFullName(), order.getOrderNumber(), formattedTotal);
        notificationService.sendPaymentConfirmationEmail(
                order.getUser().getEmail(), order.getOrderNumber(), gatewayPaymentId, formattedTotal);
    }

    private void enforcePrepaidOnly(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            return;
        }
        String normalized = paymentMethod.trim().toUpperCase(Locale.ROOT);
        if (!"RAZORPAY".equals(normalized) && !"PREPAID".equals(normalized)) {
            throw new BadRequestException("Cash on Delivery is not supported. Only prepaid online payments via Razorpay are accepted.");
        }
    }

    private ShippingAddressSnapshot resolveShippingAddress(Long userId, CheckoutDtos.CreateCheckoutOrderRequest req) {
        if (req.addressId() != null) {
            Address addr = addressRepository.findByIdAndUserId(req.addressId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Saved address not found"));
            return new ShippingAddressSnapshot(
                    addr.getFullName(), addr.getPhone(), addr.getAddressLine1(),
                    addr.getAddressLine2(), addr.getCity(), addr.getState(),
                    addr.getPostalCode(), addr.getCountry());
        }
        if (isBlank(req.fullName()) || isBlank(req.phone()) || isBlank(req.addressLine1())
                || isBlank(req.city()) || isBlank(req.state()) || isBlank(req.postalCode())) {
            throw new BadRequestException("Complete delivery address is required");
        }
        return new ShippingAddressSnapshot(
                req.fullName().trim(),
                req.phone().trim(),
                req.addressLine1().trim(),
                req.addressLine2() != null ? req.addressLine2().trim() : null,
                req.city().trim(),
                req.state().trim(),
                req.postalCode().trim(),
                !isBlank(req.country()) ? req.country().trim() : "India"
        );
    }

    private List<LineCandidate> resolveLineCandidates(Long userId, CheckoutDtos.BuyNowItem buyNow) {
        if (buyNow != null) {
            Product product = productRepository.findByIdAndArchivedFalse(buyNow.productId())
                    .filter(Product::isPublished)
                    .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
            ProductVariant variant = null;
            if (buyNow.variantId() != null) {
                variant = variantRepository.findByIdAndProductId(buyNow.variantId(), product.getId())
                        .filter(ProductVariant::isActive)
                        .orElseThrow(() -> new ResourceNotFoundException("Selected variant is unavailable"));
            } else if (!product.getVariants().isEmpty()) {
                throw new BadRequestException("Please select a product variant");
            }
            return List.of(new LineCandidate(product, variant, buyNow.quantity()));
        }

        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new BadRequestException("Your cart is empty"));
        List<LineCandidate> lines = new ArrayList<>();
        for (CartItem ci : cart.getItems()) {
            if (!ci.getProduct().isPublished() || ci.getProduct().isArchived()) {
                throw new BadRequestException("Product '" + ci.getProduct().getName() + "' is no longer available");
            }
            lines.add(new LineCandidate(ci.getProduct(), ci.getVariant(), ci.getQuantity()));
        }
        return lines;
    }

    private String generateOrderNumber() {
        return "ORD-" + Long.toString(System.currentTimeMillis(), 36).toUpperCase(Locale.ROOT)
                + "-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase(Locale.ROOT);
    }

    private boolean isBlank(String val) {
        return val == null || val.isBlank();
    }

    private record LineCandidate(Product product, ProductVariant variant, int quantity) {}

    private record ShippingAddressSnapshot(
            String fullName, String phone, String line1, String line2,
            String city, String state, String postalCode, String country
    ) {}
}
