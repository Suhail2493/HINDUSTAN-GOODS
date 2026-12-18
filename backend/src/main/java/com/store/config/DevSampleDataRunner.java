package com.store.config;

import com.store.category.Category;
import com.store.category.CategoryRepository;
import com.store.coupon.Coupon;
import com.store.coupon.CouponRepository;
import com.store.customer.Address;
import com.store.customer.AddressRepository;
import com.store.customer.Role;
import com.store.customer.RoleName;
import com.store.customer.RoleRepository;
import com.store.customer.User;
import com.store.customer.UserRepository;
import com.store.inventory.InventoryService;
import com.store.order.Order;
import com.store.order.OrderItem;
import com.store.order.OrderRepository;
import com.store.order.OrderStatus;
import com.store.payment.Payment;
import com.store.payment.PaymentRepository;
import com.store.payment.PaymentStatus;
import com.store.product.Product;
import com.store.product.ProductMedia;
import com.store.product.ProductMediaRepository;
import com.store.product.ProductRepository;
import com.store.product.ProductVariant;
import com.store.product.ProductVariantRepository;
import com.store.review.Review;
import com.store.review.ReviewRepository;
import com.store.shipping.Shipment;
import com.store.shipping.ShipmentRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
@Profile({"dev", "preview"})
public class DevSampleDataRunner implements ApplicationRunner {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductMediaRepository mediaRepository;
    private final InventoryService inventoryService;
    private final CouponRepository couponRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final AddressRepository addressRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ShipmentRepository shipmentRepository;
    private final ReviewRepository reviewRepository;
    private final PasswordEncoder passwordEncoder;

    public DevSampleDataRunner(CategoryRepository categoryRepository,
                               ProductRepository productRepository,
                               ProductVariantRepository variantRepository,
                               ProductMediaRepository mediaRepository,
                               InventoryService inventoryService,
                               CouponRepository couponRepository,
                               UserRepository userRepository,
                               RoleRepository roleRepository,
                               AddressRepository addressRepository,
                               OrderRepository orderRepository,
                               PaymentRepository paymentRepository,
                               ShipmentRepository shipmentRepository,
                               ReviewRepository reviewRepository,
                               PasswordEncoder passwordEncoder) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.mediaRepository = mediaRepository;
        this.inventoryService = inventoryService;
        this.couponRepository = couponRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.addressRepository = addressRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.shipmentRepository = shipmentRepository;
        this.reviewRepository = reviewRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (categoryRepository.count() > 0 || productRepository.count() > 0) {
            return;
        }

        Category audio = createCat("Audio & Tech", "audio-tech", "Precision wireless audio and desk gear", 1, true);
        Category carry = createCat("Everyday Carry", "everyday-carry", "Full-grain leather wallets and modular packs", 2, true);
        Category home = createCat("Home & Living", "home-living", "Warm architectural lighting and ceramics", 3, true);
        Category wellness = createCat("Work & Desk", "work-desk", "Ergonomic workspace essentials", 4, true);

        Product headphones = seedProduct(audio, "Studio ANC Wireless Headphones", "studio-anc-wireless-headphones", "AUD-101", "Hindustan Sound",
                "40dB hybrid active noise cancellation with 45-hour battery and memory-foam earcups.",
                new BigDecimal("12999.00"), new BigDecimal("9999.00"), 25, true, true, true, false,
                "/images/products/headphones.svg", 4.8, 12, 42);
        ProductVariant hpBlack = seedVariant(headphones, "AUD-101-BLK", "Matte Black", "Matte Black", 15);
        seedVariant(headphones, "AUD-101-SLV", "Warm Silver", "Warm Silver", 10);

        seedProduct(audio, "Compact Hi-Res DAC Amplifier", "compact-hi-res-dac-amp", "AUD-102", "Hindustan Sound",
                "CNC-machined aluminum USB-C DAC delivering studio-grade 32-bit clarity on desktop or mobile.",
                new BigDecimal("6499.00"), null, 18, false, false, true, true,
                "/images/products/dac-amp.svg", 4.6, 5, 19);

        Product wallet = seedProduct(carry, "Full-Grain Heritage Bifold Wallet", "full-grain-heritage-wallet", "CRY-201", "Atelier Nord",
                "Vegetable-tanned Italian leather wallet with RFID shielding and hand-burnished edges.",
                new BigDecimal("2999.00"), new BigDecimal("2299.00"), 40, true, true, false, false,
                "/images/products/wallet.svg", 4.9, 18, 65);
        ProductVariant walletBrown = seedVariant(wallet, "CRY-201-BRN", "Chestnut Brown", "Chestnut Brown", 24);
        seedVariant(wallet, "CRY-201-ESP", "Espresso Black", "Espresso Black", 16);

        seedProduct(carry, "Weatherproof 22L Commuter Backpack", "weatherproof-22l-backpack", "CRY-202", "Atelier Nord",
                "Ballistic nylon daypack with suspended 16-inch laptop sleeve and YKK AquaGuard zippers.",
                new BigDecimal("7499.00"), new BigDecimal("5999.00"), 15, true, false, true, true,
                "/images/products/backpack.svg", 4.7, 9, 28);

        Product lamp = seedProduct(home, "Architectural Brass Desk Lamp", "architectural-brass-lamp", "HOM-301", "Lumina Studio",
                "Dimmable warm-LED task lamp crafted from brushed solid brass and matte spun steel.",
                new BigDecimal("5499.00"), null, 12, true, true, false, false,
                "/images/products/desk-lamp.svg", 4.9, 14, 31);

        Product pourOver = seedProduct(home, "Hand-Thrown Ceramic Pour-Over Set", "ceramic-pour-over-set", "HOM-302", "Kanso Clay",
                "Stoneware coffee dripper and matching carafe glazed in satin oatmeal finish.",
                new BigDecimal("2499.00"), new BigDecimal("1999.00"), 30, false, false, true, true,
                "/images/products/pour-over.svg", 4.5, 7, 22);

        seedProduct(wellness, "Solid Walnut Monitor Riser", "solid-walnut-monitor-riser", "DSK-401", "Form & Timber",
                "Hand-oiled American walnut desk shelf with integrated aluminum accessory tray.",
                new BigDecimal("4999.00"), new BigDecimal("4299.00"), 22, false, true, true, false,
                "/images/products/monitor-riser.svg", 4.8, 11, 36);

        seedProduct(wellness, "Tactile Mechanical Keyboard 75%", "tactile-mechanical-keyboard-75", "DSK-402", "Keycraft",
                "Gasket-mounted hot-swappable wireless mechanical keyboard with PBT keycaps.",
                new BigDecimal("8999.00"), null, 14, true, false, false, true,
                "/images/products/keyboard.svg", 4.7, 8, 24);

        if (!couponRepository.existsByCodeIgnoreCase("WELCOME10")) {
            Coupon c = new Coupon();
            c.setCode("WELCOME10");
            c.setDescription("10% off up to ₹1,000 on orders above ₹1,500");
            c.setDiscountType("PERCENTAGE");
            c.setDiscountValue(new BigDecimal("10.00"));
            c.setMinOrderValue(new BigDecimal("1500.00"));
            c.setMaxDiscountAmount(new BigDecimal("1000.00"));
            c.setPerCustomerLimit(3);
            c.setStartsAt(Instant.now().minus(1, ChronoUnit.DAYS));
            c.setExpiresAt(Instant.now().plus(180, ChronoUnit.DAYS));
            c.setActive(true);
            couponRepository.save(c);
        }

        seedDemoCustomerAndOrders(headphones, hpBlack, wallet, walletBrown, lamp, pourOver);
    }

    private void seedDemoCustomerAndOrders(Product headphones, ProductVariant hpBlack,
                                           Product wallet, ProductVariant walletBrown,
                                           Product lamp, Product pourOver) {
        if (orderRepository.count() > 0) {
            return;
        }
        User customer = userRepository.findByEmailIgnoreCase("customer@hindustangoods.com").orElseGet(() -> {
            Role customerRole = roleRepository.findByName(RoleName.CUSTOMER)
                    .orElseThrow(() -> new IllegalStateException("CUSTOMER role missing"));
            User u = new User();
            u.setFirstName("Aarav");
            u.setLastName("Sharma");
            u.setEmail("customer@hindustangoods.com");
            u.setPhone("+91 98765 43210");
            u.setPasswordHash(passwordEncoder.encode("Customer123!"));
            u.setEmailVerified(true);
            u.setEnabled(true);
            u.getRoles().add(customerRole);
            return userRepository.save(u);
        });

        if (addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(customer.getId()).isEmpty()) {
            Address addr = new Address();
            addr.setUser(customer);
            addr.setLabel("Home");
            addr.setFullName("Aarav Sharma");
            addr.setPhone("9876543210");
            addr.setAddressLine1("14 MG Road, Indiranagar");
            addr.setAddressLine2("Near Metro Pillar 72");
            addr.setCity("Bengaluru");
            addr.setState("Karnataka");
            addr.setPostalCode("560038");
            addr.setCountry("India");
            addr.setDefault(true);
            addressRepository.save(addr);
        }

        // Order 1: Shipped & Paid (with coupon + two items + shipment tracking)
        Order shippedOrder = buildDemoOrder(
                "HG-2026-1001", customer, OrderStatus.SHIPPED, PaymentStatus.PAID,
                new BigDecimal("12298.00"), new BigDecimal("3700.00"), "WELCOME10", new BigDecimal("1000.00"),
                BigDecimal.ZERO, new BigDecimal("1875.97"), new BigDecimal("11298.00"),
                Instant.now().minus(2, ChronoUnit.DAYS)
        );
        addOrderItem(shippedOrder, headphones, hpBlack, "/images/products/headphones.svg", 1,
                new BigDecimal("12999.00"), new BigDecimal("9999.00"), new BigDecimal("1525.27"));
        addOrderItem(shippedOrder, wallet, walletBrown, "/images/products/wallet.svg", 1,
                new BigDecimal("2999.00"), new BigDecimal("2299.00"), new BigDecimal("350.70"));
        shippedOrder = orderRepository.save(shippedOrder);

        savePayment(shippedOrder, "order_demo_1001", "pay_demo_1001", "upi",
                new BigDecimal("11298.00"), PaymentStatus.PAID, Instant.now().minus(2, ChronoUnit.DAYS));
        saveShipment(shippedOrder, "BlueDart Express", "BD98451230IN", "IN_TRANSIT",
                Instant.now().minus(1, ChronoUnit.DAYS), Instant.now().plus(2, ChronoUnit.DAYS), null);

        // Order 2: Delivered & Paid (allows Request Return + includes verified Review)
        Order deliveredOrder = buildDemoOrder(
                "HG-2026-1002", customer, OrderStatus.DELIVERED, PaymentStatus.PAID,
                new BigDecimal("5499.00"), BigDecimal.ZERO, null, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("838.83"), new BigDecimal("5499.00"),
                Instant.now().minus(7, ChronoUnit.DAYS)
        );
        addOrderItem(deliveredOrder, lamp, null, "/images/products/desk-lamp.svg", 1,
                new BigDecimal("5499.00"), new BigDecimal("5499.00"), new BigDecimal("838.83"));
        deliveredOrder = orderRepository.save(deliveredOrder);

        savePayment(deliveredOrder, "order_demo_1002", "pay_demo_1002", "card",
                new BigDecimal("5499.00"), PaymentStatus.PAID, Instant.now().minus(7, ChronoUnit.DAYS));
        saveShipment(deliveredOrder, "Delhivery Surface", "DL77319044IN", "DELIVERED",
                Instant.now().minus(6, ChronoUnit.DAYS), Instant.now().minus(3, ChronoUnit.DAYS),
                Instant.now().minus(3, ChronoUnit.DAYS));

        Review review = new Review();
        review.setProduct(lamp);
        review.setUser(customer);
        review.setOrderItem(deliveredOrder.getItems().get(0));
        review.setRating(5);
        review.setTitle("Warm studio glow and solid brass weight");
        review.setComment("Looks stunning on my study desk. Packaging was super sturdy and delivery was right on schedule.");
        review.setVerifiedPurchase(true);
        review.setStatus("APPROVED");
        review.setAdminReply("Thank you for choosing Hindustan Goods, Aarav! Glad the lamp elevates your workspace.");
        review.setAdminRepliedAt(Instant.now().minus(2, ChronoUnit.DAYS));
        reviewRepository.save(review);

        // Order 3: Pending Payment (allows testing Retry Payment / Cancel Order actions)
        Order pendingOrder = buildDemoOrder(
                "HG-2026-1003", customer, OrderStatus.PENDING_PAYMENT, PaymentStatus.CREATED,
                new BigDecimal("1999.00"), new BigDecimal("500.00"), null, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("304.93"), new BigDecimal("1999.00"),
                null
        );
        pendingOrder.setStockReservedUntil(Instant.now().plus(20, ChronoUnit.MINUTES));
        addOrderItem(pendingOrder, pourOver, null, "/images/products/pour-over.svg", 1,
                new BigDecimal("2499.00"), new BigDecimal("1999.00"), new BigDecimal("304.93"));
        pendingOrder = orderRepository.save(pendingOrder);

        savePayment(pendingOrder, "order_demo_1003", null, null,
                new BigDecimal("1999.00"), PaymentStatus.CREATED, null);
    }

    private Order buildDemoOrder(String orderNumber, User customer, OrderStatus status, PaymentStatus payStatus,
                                 BigDecimal subtotal, BigDecimal productDiscount, String couponCode,
                                 BigDecimal couponDiscount, BigDecimal shipping, BigDecimal tax,
                                 BigDecimal total, Instant confirmedAt) {
        Order o = new Order();
        o.setOrderNumber(orderNumber);
        o.setUser(customer);
        o.setOrderStatus(status);
        o.setPaymentStatus(payStatus);
        o.setCurrency("INR");
        o.setSubtotalAmount(subtotal);
        o.setProductDiscountAmount(productDiscount);
        o.setCouponCode(couponCode);
        o.setCouponDiscountAmount(couponDiscount);
        o.setShippingAmount(shipping);
        o.setTaxAmount(tax);
        o.setTotalAmount(total);
        o.setShippingFullName("Aarav Sharma");
        o.setShippingPhone("9876543210");
        o.setShippingLine1("14 MG Road, Indiranagar");
        o.setShippingLine2("Near Metro Pillar 72");
        o.setShippingCity("Bengaluru");
        o.setShippingState("Karnataka");
        o.setShippingPostalCode("560038");
        o.setShippingCountry("India");
        o.setConfirmedAt(confirmedAt);
        return o;
    }

    private void addOrderItem(Order order, Product product, ProductVariant variant, String thumbUrl,
                              int qty, BigDecimal regPrice, BigDecimal salePrice, BigDecimal tax) {
        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setProduct(product);
        item.setVariant(variant);
        item.setSku(variant != null ? variant.getSku() : product.getSku());
        item.setProductName(product.getName());
        item.setVariantName(variant != null ? variant.getVariantName() : null);
        item.setThumbnailUrl(thumbUrl);
        item.setQuantity(qty);
        item.setUnitRegularPrice(regPrice);
        item.setUnitSalePrice(salePrice);
        item.setTaxAmount(tax);
        item.setLineTotal(salePrice.multiply(BigDecimal.valueOf(qty)));
        order.getItems().add(item);
    }

    private void savePayment(Order order, String gatewayOrderId, String gatewayPaymentId, String method,
                             BigDecimal amount, PaymentStatus status, Instant paidAt) {
        Payment p = new Payment();
        p.setOrder(order);
        p.setGateway("RAZORPAY");
        p.setGatewayOrderId(gatewayOrderId);
        p.setGatewayPaymentId(gatewayPaymentId);
        p.setMethodDetail(method);
        p.setAmount(amount);
        p.setCurrency("INR");
        p.setStatus(status);
        p.setPaidAt(paidAt);
        paymentRepository.save(p);
    }

    private void saveShipment(Order order, String courier, String tracking, String deliveryStatus,
                              Instant shippedAt, Instant estimatedDeliveryAt, Instant deliveredAt) {
        Shipment s = new Shipment();
        s.setOrder(order);
        s.setCourierName(courier);
        s.setTrackingNumber(tracking);
        s.setDeliveryStatus(deliveryStatus);
        s.setShippedAt(shippedAt);
        s.setEstimatedDeliveryAt(estimatedDeliveryAt);
        s.setDeliveredAt(deliveredAt);
        shipmentRepository.save(s);
    }

    private Category createCat(String name, String slug, String desc, int order, boolean featured) {
        Category c = new Category();
        c.setName(name);
        c.setSlug(slug);
        c.setDescription(desc);
        c.setDisplayOrder(order);
        c.setFeatured(featured);
        c.setActive(true);
        return categoryRepository.save(c);
    }

    private Product seedProduct(Category cat, String name, String slug, String sku, String brand,
                                String shortDesc, BigDecimal reg, BigDecimal disc, int stock,
                                boolean featured, boolean bestseller, boolean trending, boolean isNew,
                                String imageUrl, double rating, int reviewCount, int totalSold) {
        Product p = new Product();
        p.setCategory(cat);
        p.setName(name);
        p.setSlug(slug);
        p.setSku(sku);
        p.setBrand(brand);
        p.setShortDescription(shortDesc);
        p.setDescription(shortDesc + " Built for daily longevity and backed by a 1-year warranty.");
        p.setSpecificationsJson("{\"Warranty\":\"1 Year\",\"Material\":\"Premium Grade\",\"Dispatch\":\"24-48 Hours\"}");
        p.setRegularPrice(reg);
        p.setDiscountedPrice(disc);
        p.setTaxRate(new BigDecimal("18.00"));
        p.setFeatured(featured);
        p.setBestseller(bestseller);
        p.setTrending(trending);
        p.setNewArrival(isNew);
        p.setPublished(true);
        p.setAverageRating(BigDecimal.valueOf(rating));
        p.setReviewCount(reviewCount);
        p.setTotalSold(totalSold);
        p.setMetaTitle(name + " | Hindustan Goods");
        p.setMetaDescription(shortDesc);
        p = productRepository.save(p);

        ProductMedia media = new ProductMedia();
        media.setProduct(p);
        media.setStorageProvider("LOCAL");
        media.setObjectKey("sample/" + slug + ".svg");
        media.setPublicUrl(imageUrl);
        media.setThumbnailUrl(imageUrl);
        media.setMediaType("IMAGE");
        media.setMimeType("image/svg+xml");
        media.setOriginalFilename(slug + ".svg");
        media.setFileSize(2048L);
        media.setAltText(name);
        media.setDisplayOrder(0);
        media.setPrimary(true);
        mediaRepository.save(media);

        inventoryService.initializeInventory(p, null, sku, stock, 5);
        return p;
    }

    private ProductVariant seedVariant(Product product, String sku, String name, String color, int stock) {
        ProductVariant v = new ProductVariant();
        v.setProduct(product);
        v.setSku(sku);
        v.setVariantName(name);
        v.setColor(color);
        v.setActive(true);
        v = variantRepository.save(v);
        inventoryService.initializeInventory(product, v, sku, stock, 3);
        return v;
    }
}
