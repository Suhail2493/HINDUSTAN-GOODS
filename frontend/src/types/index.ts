export type RoleName =
  | "CUSTOMER"
  | "SUPER_ADMIN"
  | "ADMIN"
  | "INVENTORY_MANAGER"
  | "ORDER_MANAGER"
  | "CUSTOMER_SUPPORT";

export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
  errors?: Record<string, string>;
  timestamp: string;
}

export interface PagedResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface UserDto {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  phone?: string;
  emailVerified: boolean;
  enabled: boolean;
  roles: RoleName[];
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  user: UserDto;
}

export interface AddressDto {
  id: number;
  label: string;
  fullName: string;
  phone: string;
  addressLine1: string;
  addressLine2?: string;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  isDefault: boolean;
}

export interface CategoryDto {
  id: number;
  parentId?: number;
  parentName?: string;
  name: string;
  slug: string;
  description?: string;
  imageUrl?: string;
  metaTitle?: string;
  metaDescription?: string;
  displayOrder: number;
  isFeatured: boolean;
  active: boolean;
  children: CategoryDto[];
}

export interface ProductMediaDto {
  id: number;
  productId: number;
  variantId?: number | null;
  storageProvider: string;
  objectKey: string;
  thumbnailKey?: string | null;
  publicUrl: string;
  thumbnailUrl?: string | null;
  mediaType: "IMAGE" | "VIDEO";
  mimeType: string;
  originalFilename: string;
  fileSize: number;
  width?: number | null;
  height?: number | null;
  altText?: string | null;
  displayOrder: number;
  isPrimary: boolean;
  createdAt: string;
}

export interface ProductVariantDto {
  id: number;
  productId: number;
  sku: string;
  variantName: string;
  color?: string;
  size?: string;
  modelOption?: string;
  regularPrice: number;
  effectivePrice: number;
  priceOverride?: number;
  discountedPriceOverride?: number;
  stockQuantity: number;
  active: boolean;
  media: ProductMediaDto[];
}

export interface ProductSummaryDto {
  id: number;
  name: string;
  slug: string;
  sku: string;
  brand?: string;
  categoryId: number;
  categoryName: string;
  categorySlug: string;
  regularPrice: number;
  discountedPrice?: number | null;
  effectivePrice: number;
  discountPercentage: number;
  averageRating: number;
  reviewCount: number;
  totalSold: number;
  stockQuantity: number;
  inStock: boolean;
  isFeatured: boolean;
  isBestseller: boolean;
  isTrending: boolean;
  isNewArrival: boolean;
  published: boolean;
  primaryImageUrl?: string | null;
  primaryThumbnailUrl?: string | null;
}

export interface ProductDetailDto extends ProductSummaryDto {
  shortDescription?: string;
  description?: string;
  specificationsJson?: string;
  taxRate: number;
  weightGrams?: number;
  metaTitle?: string;
  metaDescription?: string;
  metaKeywords?: string;
  media: ProductMediaDto[];
  variants: ProductVariantDto[];
  relatedProducts: ProductSummaryDto[];
  createdAt: string;
  updatedAt: string;
}

export interface CartItemDto {
  id: number;
  productId: number;
  productName: string;
  productSlug: string;
  variantId?: number | null;
  variantName?: string | null;
  sku: string;
  thumbnailUrl?: string | null;
  quantity: number;
  availableStock: number;
  unitRegularPrice: number;
  unitSalePrice: number;
  lineTotal: number;
}

export interface CartDto {
  id: number;
  items: CartItemDto[];
  totalItems: number;
  regularSubtotal: number;
  saleSubtotal: number;
  productDiscount: number;
  appliedCouponCode?: string | null;
  couponDiscount: number;
  shippingAmount: number;
  includedTaxAmount: number;
  totalPayable: number;
  paymentMode: "PREPAID_ONLY";
}

export interface CheckoutOrderResponse {
  orderNumber: string;
  razorpayOrderId: string;
  razorpayKeyId: string;
  amountPaise: number;
  totalAmount: number;
  currency: string;
  customerName: string;
  customerEmail: string;
  customerPhone: string;
  paymentMode: "PREPAID_ONLY";
}

export type OrderStatus =
  | "PENDING_PAYMENT"
  | "CONFIRMED"
  | "PROCESSING"
  | "SHIPPED"
  | "DELIVERED"
  | "CANCELLED"
  | "RETURN_REQUESTED"
  | "RETURNED";

export type PaymentStatus =
  | "CREATED"
  | "PENDING"
  | "PAID"
  | "FAILED"
  | "REFUNDED"
  | "PARTIALLY_REFUNDED";

export interface OrderSummaryDto {
  id: number;
  orderNumber: string;
  customerName: string;
  customerEmail: string;
  orderStatus: OrderStatus;
  paymentStatus: PaymentStatus;
  paymentMethod: "RAZORPAY";
  totalAmount: number;
  currency: string;
  itemCount: number;
  createdAt: string;
}

export interface OrderDetailDto {
  id: number;
  orderNumber: string;
  customerId: number;
  customerName: string;
  customerEmail: string;
  orderStatus: OrderStatus;
  paymentStatus: PaymentStatus;
  paymentMethod: "RAZORPAY";
  currency: string;
  subtotalAmount: number;
  productDiscountAmount: number;
  couponCode?: string;
  couponDiscountAmount: number;
  shippingAmount: number;
  taxAmount: number;
  totalAmount: number;
  shippingFullName: string;
  shippingPhone: string;
  shippingLine1: string;
  shippingLine2?: string;
  shippingCity: string;
  shippingState: string;
  shippingPostalCode: string;
  shippingCountry: string;
  customerNotes?: string;
  confirmedAt?: string;
  cancelledAt?: string;
  cancellationReason?: string;
  items: Array<{
    id: number;
    productId: number;
    variantId?: number;
    sku: string;
    productName: string;
    variantName?: string;
    thumbnailUrl?: string;
    quantity: number;
    unitRegularPrice: number;
    unitSalePrice: number;
    taxAmount: number;
    lineTotal: number;
  }>;
  payments: Array<{
    id: number;
    gateway: string;
    gatewayOrderId: string;
    gatewayPaymentId?: string;
    methodDetail?: string;
    amount: number;
    currency: string;
    status: PaymentStatus;
    failureCode?: string;
    failureDescription?: string;
    paidAt?: string;
    createdAt: string;
  }>;
  shipment?: {
    courierName?: string;
    trackingNumber?: string;
    trackingUrl?: string;
    deliveryStatus: string;
    shippedAt?: string;
    estimatedDeliveryAt?: string;
    deliveredAt?: string;
    notes?: string;
  } | null;
  refunds: RefundDto[];
  createdAt: string;
  updatedAt: string;
}

export interface RefundDto {
  id: number;
  orderNumber: string;
  gatewayRefundId?: string;
  amount: number;
  currency: string;
  status: string;
  reason?: string;
  processedAt?: string;
  createdAt: string;
}

export interface ReturnDto {
  id: number;
  orderNumber: string;
  reason: string;
  comments?: string;
  status: string;
  adminNotes?: string;
  requestedAt: string;
  resolvedAt?: string;
}

export interface ReviewDto {
  id: number;
  productId: number;
  productName: string;
  productSlug: string;
  authorName: string;
  rating: number;
  title: string;
  comment: string;
  verifiedPurchase: boolean;
  status: string;
  reportedCount: number;
  reportReason?: string;
  adminReply?: string;
  adminRepliedAt?: string;
  imageUrls: string[];
  createdAt: string;
}

export interface ProductReviewsSummaryDto {
  averageRating: number;
  totalReviews: number;
  ratingDistribution: Record<number, number>;
  reviews: PagedResponse<ReviewDto>;
}

export interface BannerDto {
  id: number;
  title: string;
  subtitle?: string;
  badgeText?: string;
  ctaLabel?: string;
  ctaUrl?: string;
  placement: string;
  imageUrl: string;
  mobileImageUrl?: string;
  displayOrder: number;
  active: boolean;
}

export interface HomepagePayloadDto {
  banners: BannerDto[];
  featuredCategories: CategoryDto[];
  sections: Array<{
    sectionKey: string;
    title: string;
    subtitle?: string;
    displayOrder: number;
    products: ProductSummaryDto[];
  }>;
  settings: Record<string, string>;
}

export interface DashboardOverviewDto {
  totalRevenue: number;
  grossVerifiedRevenue: number;
  totalRefunds: number;
  totalOrders: number;
  totalPaidOrders: number;
  totalCustomers: number;
  totalProducts: number;
  pendingOrders: number;
  confirmedOrders: number;
  processingOrders: number;
  shippedOrders: number;
  deliveredOrders: number;
  cancelledOrders: number;
  lowStockProducts: Array<{
    productId: number;
    productName: string;
    sku: string;
    sellableQuantity: number;
    lowStockThreshold: number;
  }>;
  recentOrders: OrderSummaryDto[];
  topSellingProducts: ProductSummaryDto[];
  salesSeries: Array<{
    label: string;
    revenue: number;
    orderCount: number;
  }>;
}
