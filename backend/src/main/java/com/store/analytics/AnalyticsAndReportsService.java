package com.store.analytics;

import com.store.customer.RoleName;
import com.store.customer.User;
import com.store.customer.UserRepository;
import com.store.exception.BadRequestException;
import com.store.inventory.Inventory;
import com.store.inventory.InventoryRepository;
import com.store.order.*;
import com.store.payment.*;
import com.store.product.Product;
import com.store.product.ProductDtos;
import com.store.product.ProductRepository;
import com.store.product.ProductService;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.*;

@Service
public class AnalyticsAndReportsService {

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductService productService;
    private final OrderMapper orderMapper;

    public AnalyticsAndReportsService(PaymentRepository paymentRepository,
                                      RefundRepository refundRepository,
                                      OrderRepository orderRepository,
                                      UserRepository userRepository,
                                      ProductRepository productRepository,
                                      InventoryRepository inventoryRepository,
                                      ProductService productService,
                                      OrderMapper orderMapper) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.inventoryRepository = inventoryRepository;
        this.productService = productService;
        this.orderMapper = orderMapper;
    }

    @Transactional(readOnly = true)
    public DashboardOverviewDto getOverview(String period) {
        BigDecimal grossVerified = paymentRepository.sumVerifiedRevenue();
        BigDecimal totalRefunds = refundRepository.sumProcessedRefunds();
        BigDecimal netVerifiedRevenue = grossVerified.subtract(totalRefunds).max(BigDecimal.ZERO);

        long totalOrders = orderRepository.count();
        long totalPaidOrders = paymentRepository.countByStatus(PaymentStatus.PAID)
                + paymentRepository.countByStatus(PaymentStatus.PARTIALLY_REFUNDED);
        long totalCustomers = userRepository.countByRoleName(RoleName.CUSTOMER);
        long totalProducts = productRepository.countByArchivedFalse();

        long pendingOrders = orderRepository.countByOrderStatus(OrderStatus.PENDING_PAYMENT);
        long confirmedOrders = orderRepository.countByOrderStatus(OrderStatus.CONFIRMED);
        long processingOrders = orderRepository.countByOrderStatus(OrderStatus.PROCESSING);
        long shippedOrders = orderRepository.countByOrderStatus(OrderStatus.SHIPPED);
        long deliveredOrders = orderRepository.countByOrderStatus(OrderStatus.DELIVERED);
        long cancelledOrders = orderRepository.countByOrderStatus(OrderStatus.CANCELLED);

        List<LowStockAlertDto> lowStockProducts = inventoryRepository
                .findLowStockItems(PageRequest.of(0, 10))
                .getContent()
                .stream()
                .map(i -> new LowStockAlertDto(
                        i.getProduct().getId(),
                        i.getProduct().getName(),
                        i.getSku(),
                        i.getSellableQuantity(),
                        i.getLowStockThreshold()
                ))
                .toList();

        List<OrderDtos.OrderSummaryDto> recentOrders = orderRepository
                .findAll(PageRequest.of(0, 8, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent()
                .stream()
                .map(orderMapper::toSummary)
                .toList();

        List<ProductDtos.ProductSummaryDto> topSellingProducts = productService.searchPublic(
                null, null, null, null, null, null, null, null,
                null, null, null, null, null, "popularity", 0, 6).items();

        List<SalesSeriesPoint> series = buildSalesSeries(period != null ? period.toLowerCase(Locale.ROOT) : "daily");

        return new DashboardOverviewDto(
                netVerifiedRevenue,
                grossVerified,
                totalRefunds,
                totalOrders,
                totalPaidOrders,
                totalCustomers,
                totalProducts,
                pendingOrders,
                confirmedOrders,
                processingOrders,
                shippedOrders,
                deliveredOrders,
                cancelledOrders,
                lowStockProducts,
                recentOrders,
                topSellingProducts,
                series
        );
    }

    @Transactional(readOnly = true)
    public String exportCsv(String reportType) {
        String type = reportType != null ? reportType.trim().toLowerCase(Locale.ROOT) : "";
        StringWriter sw = new StringWriter();
        try {
            switch (type) {
                case "sales", "revenue" -> exportSalesCsv(sw);
                case "orders" -> exportOrdersCsv(sw);
                case "payments" -> exportPaymentsCsv(sw);
                case "products" -> exportProductsCsv(sw);
                case "customers" -> exportCustomersCsv(sw);
                case "inventory" -> exportInventoryCsv(sw);
                default -> throw new BadRequestException(
                        "Unsupported report type. Allowed: sales, revenue, orders, payments, products, customers, inventory");
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed generating CSV report", ex);
        }
        return sw.toString();
    }

    private List<SalesSeriesPoint> buildSalesSeries(String period) {
        List<Payment> settled = paymentRepository.findAll().stream()
                .filter(p -> p.getStatus() == PaymentStatus.PAID
                        || p.getStatus() == PaymentStatus.PARTIALLY_REFUNDED)
                .filter(p -> p.getPaidAt() != null)
                .sorted(Comparator.comparing(Payment::getPaidAt))
                .toList();

        Map<String, BigDecimal> revenueByBucket = new LinkedHashMap<>();
        Map<String, Long> countByBucket = new LinkedHashMap<>();

        for (Payment p : settled) {
            String key = bucketKey(p.getPaidAt(), period);
            revenueByBucket.merge(key, p.getAmount(), BigDecimal::add);
            countByBucket.merge(key, 1L, Long::sum);
        }

        List<SalesSeriesPoint> points = new ArrayList<>();
        for (String key : revenueByBucket.keySet()) {
            points.add(new SalesSeriesPoint(key, revenueByBucket.get(key), countByBucket.get(key)));
        }
        return points;
    }

    private String bucketKey(Instant instant, String period) {
        LocalDate d = instant.atZone(ZoneOffset.UTC).toLocalDate();
        return switch (period) {
            case "weekly" -> d.getYear() + "-W" + String.format("%02d", d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
            case "monthly" -> d.format(DateTimeFormatter.ofPattern("yyyy-MM"));
            case "yearly" -> String.valueOf(d.getYear());
            default -> d.toString();
        };
    }

    private void exportSalesCsv(StringWriter sw) throws IOException {
        try (CSVPrinter csv = new CSVPrinter(sw, CSVFormat.DEFAULT.builder()
                .setHeader("Date", "Paid Orders", "Verified Revenue INR").build())) {
            for (SalesSeriesPoint p : buildSalesSeries("daily")) {
                csv.printRecord(p.label(), p.orderCount(), p.revenue());
            }
        }
    }

    private void exportOrdersCsv(StringWriter sw) throws IOException {
        try (CSVPrinter csv = new CSVPrinter(sw, CSVFormat.DEFAULT.builder()
                .setHeader("Order Number", "Customer Email", "Order Status", "Payment Status",
                        "Payment Method", "Total INR", "Created At").build())) {
            for (Order o : orderRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))) {
                csv.printRecord(o.getOrderNumber(), o.getUser().getEmail(), o.getOrderStatus(),
                        o.getPaymentStatus(), o.getPaymentMethod(), o.getTotalAmount(), o.getCreatedAt());
            }
        }
    }

    private void exportPaymentsCsv(StringWriter sw) throws IOException {
        try (CSVPrinter csv = new CSVPrinter(sw, CSVFormat.DEFAULT.builder()
                .setHeader("Order Number", "Gateway", "Gateway Order ID", "Gateway Payment ID",
                        "Method", "Amount INR", "Status", "Paid At").build())) {
            for (Payment p : paymentRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))) {
                csv.printRecord(p.getOrder().getOrderNumber(), p.getGateway(), p.getGatewayOrderId(),
                        p.getGatewayPaymentId(), p.getMethodDetail(), p.getAmount(), p.getStatus(), p.getPaidAt());
            }
        }
    }

    private void exportProductsCsv(StringWriter sw) throws IOException {
        try (CSVPrinter csv = new CSVPrinter(sw, CSVFormat.DEFAULT.builder()
                .setHeader("SKU", "Name", "Category", "Brand", "Regular Price",
                        "Discounted Price", "Rating", "Reviews", "Units Sold", "Published").build())) {
            for (Product p : productRepository.findAll()) {
                if (p.isArchived()) continue;
                csv.printRecord(p.getSku(), p.getName(), p.getCategory().getName(), p.getBrand(),
                        p.getRegularPrice(), p.getDiscountedPrice(), p.getAverageRating(),
                        p.getReviewCount(), p.getTotalSold(), p.isPublished());
            }
        }
    }

    private void exportCustomersCsv(StringWriter sw) throws IOException {
        try (CSVPrinter csv = new CSVPrinter(sw, CSVFormat.DEFAULT.builder()
                .setHeader("ID", "Name", "Email", "Phone", "Verified", "Enabled", "Joined At").build())) {
            for (User u : userRepository.findAll()) {
                csv.printRecord(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(),
                        u.isEmailVerified(), u.isEnabled(), u.getCreatedAt());
            }
        }
    }

    private void exportInventoryCsv(StringWriter sw) throws IOException {
        try (CSVPrinter csv = new CSVPrinter(sw, CSVFormat.DEFAULT.builder()
                .setHeader("SKU", "Product", "Available", "Reserved", "Sellable", "Low Stock Threshold").build())) {
            for (Inventory i : inventoryRepository.findAll()) {
                csv.printRecord(i.getSku(), i.getProduct().getName(), i.getQuantityAvailable(),
                        i.getQuantityReserved(), i.getSellableQuantity(), i.getLowStockThreshold());
            }
        }
    }

    public record LowStockAlertDto(Long productId, String productName, String sku,
                                   int sellableQuantity, int lowStockThreshold) {}

    public record SalesSeriesPoint(String label, BigDecimal revenue, long orderCount) {}

    public record DashboardOverviewDto(
            BigDecimal totalRevenue,
            BigDecimal grossVerifiedRevenue,
            BigDecimal totalRefunds,
            long totalOrders,
            long totalPaidOrders,
            long totalCustomers,
            long totalProducts,
            long pendingOrders,
            long confirmedOrders,
            long processingOrders,
            long shippedOrders,
            long deliveredOrders,
            long cancelledOrders,
            List<LowStockAlertDto> lowStockProducts,
            List<OrderDtos.OrderSummaryDto> recentOrders,
            List<ProductDtos.ProductSummaryDto> topSellingProducts,
            List<SalesSeriesPoint> salesSeries
    ) {}
}
