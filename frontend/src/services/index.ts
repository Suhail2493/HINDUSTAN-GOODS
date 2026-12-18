import { apiClient, getRefreshToken } from "@/lib/api";
import type {
  AddressDto,
  ApiResponse,
  AuthResponse,
  BannerDto,
  CartDto,
  CategoryDto,
  CheckoutOrderResponse,
  DashboardOverviewDto,
  HomepagePayloadDto,
  OrderDetailDto,
  OrderSummaryDto,
  PagedResponse,
  ProductDetailDto,
  ProductMediaDto,
  ProductReviewsSummaryDto,
  ProductSummaryDto,
  RefundDto,
  ReturnDto,
  ReviewDto,
  UserDto,
} from "@/types";

export const authService = {
  register: (payload: {
    firstName: string;
    lastName: string;
    email: string;
    phone?: string;
    password: string;
  }) => apiClient.post<ApiResponse<AuthResponse>>("/auth/register", payload).then((r) => r.data.data),

  login: (payload: { email: string; password: string }) =>
    apiClient.post<ApiResponse<AuthResponse>>("/auth/login", payload).then((r) => r.data.data),

  logout: () =>
    apiClient.post("/auth/logout", { refreshToken: getRefreshToken() || "" }).catch(() => undefined),

  verifyEmail: (token: string) =>
    apiClient.post<ApiResponse<void>>("/auth/verify-email", { token }).then((r) => r.data),

  forgotPassword: (email: string) =>
    apiClient.post<ApiResponse<void>>("/auth/forgot-password", { email }).then((r) => r.data),

  resetPassword: (payload: { token: string; newPassword: string }) =>
    apiClient.post<ApiResponse<void>>("/auth/reset-password", payload).then((r) => r.data),
};

export const accountService = {
  getProfile: () => apiClient.get<ApiResponse<UserDto>>("/account/profile").then((r) => r.data.data),

  updateProfile: (payload: { firstName: string; lastName: string; phone?: string }) =>
    apiClient.put<ApiResponse<UserDto>>("/account/profile", payload).then((r) => r.data.data),

  changePassword: (payload: { currentPassword: string; newPassword: string }) =>
    apiClient.put<ApiResponse<void>>("/account/password", payload).then((r) => r.data),

  listAddresses: () =>
    apiClient.get<ApiResponse<AddressDto[]>>("/account/addresses").then((r) => r.data.data),

  createAddress: (payload: Omit<AddressDto, "id">) =>
    apiClient.post<ApiResponse<AddressDto>>("/account/addresses", payload).then((r) => r.data.data),

  updateAddress: (id: number, payload: Omit<AddressDto, "id">) =>
    apiClient.put<ApiResponse<AddressDto>>(`/account/addresses/${id}`, payload).then((r) => r.data.data),

  deleteAddress: (id: number) =>
    apiClient.delete<ApiResponse<void>>(`/account/addresses/${id}`).then((r) => r.data),

  listWishlist: () =>
    apiClient.get<ApiResponse<ProductSummaryDto[]>>("/account/wishlist").then((r) => r.data.data),

  addToWishlist: (productId: number) =>
    apiClient.post<ApiResponse<void>>(`/account/wishlist/${productId}`).then((r) => r.data),

  removeFromWishlist: (productId: number) =>
    apiClient.delete<ApiResponse<void>>(`/account/wishlist/${productId}`).then((r) => r.data),

  listOrders: (page = 0, size = 10) =>
    apiClient.get<ApiResponse<PagedResponse<OrderSummaryDto>>>("/account/orders", { params: { page, size } }).then((r) => r.data.data),

  getOrder: (orderNumber: string) =>
    apiClient.get<ApiResponse<OrderDetailDto>>(`/account/orders/${orderNumber}`).then((r) => r.data.data),

  cancelOrder: (orderNumber: string, reason?: string) =>
    apiClient.post<ApiResponse<OrderDetailDto>>(`/account/orders/${orderNumber}/cancel`, { reason }).then((r) => r.data.data),

  requestReturn: (orderNumber: string, payload: { reason: string; comments?: string }) =>
    apiClient.post<ApiResponse<ReturnDto>>(`/account/orders/${orderNumber}/returns`, payload).then((r) => r.data.data),

  listReturns: () =>
    apiClient.get<ApiResponse<ReturnDto[]>>("/account/returns").then((r) => r.data.data),

  listRefunds: () =>
    apiClient.get<ApiResponse<RefundDto[]>>("/account/refunds").then((r) => r.data.data),

  listMyReviews: (page = 0) =>
    apiClient.get<ApiResponse<PagedResponse<ReviewDto>>>("/account/reviews", { params: { page } }).then((r) => r.data.data),
};

export const catalogService = {
  getHomepage: () =>
    apiClient.get<ApiResponse<HomepagePayloadDto>>("/cms/homepage").then((r) => r.data.data),

  listCategories: () =>
    apiClient.get<ApiResponse<CategoryDto[]>>("/categories").then((r) => r.data.data),

  getCategoryBySlug: (slug: string) =>
    apiClient.get<ApiResponse<CategoryDto>>(`/categories/${slug}`).then((r) => r.data.data),

  listProducts: (params: Record<string, string | number | boolean | undefined>) =>
    apiClient.get<ApiResponse<PagedResponse<ProductSummaryDto>>>("/products", { params }).then((r) => r.data.data),

  suggestions: (q: string) =>
    apiClient.get<ApiResponse<{ products: ProductSummaryDto[]; brands: string[] }>>("/products/suggestions", { params: { q } }).then((r) => r.data.data),

  listBrands: () =>
    apiClient.get<ApiResponse<string[]>>("/products/brands").then((r) => r.data.data),

  getProductBySlug: (slug: string) =>
    apiClient.get<ApiResponse<ProductDetailDto>>(`/products/${slug}`).then((r) => r.data.data),

  listProductReviews: (productId: number, sort = "newest", page = 0) =>
    apiClient.get<ApiResponse<ProductReviewsSummaryDto>>(`/reviews/product/${productId}`, { params: { sort, page } }).then((r) => r.data.data),

  checkReviewEligibility: (productId: number) =>
    apiClient.get<ApiResponse<{ eligible: boolean }>>(`/reviews/product/${productId}/eligibility`).then((r) => r.data.data),

  submitReview: (productId: number, review: { rating: number; title: string; comment: string }, files?: File[]) => {
    const fd = new FormData();
    fd.append("review", new Blob([JSON.stringify(review)], { type: "application/json" }));
    files?.forEach((f) => fd.append("images", f));
    return apiClient.post<ApiResponse<ReviewDto>>(`/reviews/product/${productId}`, fd, {
      headers: { "Content-Type": "multipart/form-data" },
    }).then((r) => r.data.data);
  },

  reportReview: (reviewId: number, reason: string) =>
    apiClient.post<ApiResponse<void>>(`/reviews/${reviewId}/report`, { reason }).then((r) => r.data),

  subscribeNewsletter: (email: string) =>
    apiClient.post<ApiResponse<void>>("/newsletter/subscribe", { email }).then((r) => r.data),

  submitContact: (payload: {
    name: string;
    email: string;
    phone: string;
    subject: string;
    message: string;
    website?: string;
  }) => apiClient.post<ApiResponse<Record<string, unknown>>>("/contact", payload).then((r) => r.data),

  getShippingConfig: () =>
    apiClient.get<ApiResponse<{ flatRate: number; freeShippingThreshold: number; estimatedDays: string }>>("/shipping/config").then((r) => r.data.data),
};

export const cartService = {
  get: () => apiClient.get<ApiResponse<CartDto>>("/cart").then((r) => r.data.data),
  addItem: (payload: { productId: number; variantId?: number | null; quantity: number }) =>
    apiClient.post<ApiResponse<CartDto>>("/cart/items", payload).then((r) => r.data.data),
  updateItem: (itemId: number, quantity: number) =>
    apiClient.put<ApiResponse<CartDto>>(`/cart/items/${itemId}`, { quantity }).then((r) => r.data.data),
  removeItem: (itemId: number) =>
    apiClient.delete<ApiResponse<CartDto>>(`/cart/items/${itemId}`).then((r) => r.data.data),
  applyCoupon: (couponCode: string) =>
    apiClient.post<ApiResponse<CartDto>>("/cart/coupon", { couponCode }).then((r) => r.data.data),
  mergeGuestCart: () =>
    apiClient.post<ApiResponse<CartDto>>("/cart/merge").then((r) => r.data.data),
};

export const checkoutService = {
  createOrder: (payload: Record<string, unknown>) =>
    apiClient.post<ApiResponse<CheckoutOrderResponse>>("/checkout/create-order", payload).then((r) => r.data.data),

  retryPayment: (orderNumber: string) =>
    apiClient.post<ApiResponse<CheckoutOrderResponse>>(`/checkout/orders/${orderNumber}/retry-payment`).then((r) => r.data.data),

  verifyPayment: (payload: {
    orderNumber: string;
    razorpayOrderId: string;
    razorpayPaymentId: string;
    razorpaySignature: string;
    methodDetail?: string;
  }) => apiClient.post<ApiResponse<OrderDetailDto>>("/payments/verify", payload).then((r) => r.data.data),

  failPayment: (payload: {
    orderNumber: string;
    razorpayOrderId: string;
    failureCode?: string;
    failureDescription?: string;
  }) => apiClient.post<ApiResponse<OrderDetailDto>>("/payments/fail", payload).then((r) => r.data.data),
};

export const adminService = {
  getOverview: (period = "daily") =>
    apiClient.get<ApiResponse<DashboardOverviewDto>>("/admin/analytics/overview", { params: { period } }).then((r) => r.data.data),

  listProducts: (params: { q?: string; categoryId?: number; published?: boolean; page?: number; size?: number }) =>
    apiClient.get<ApiResponse<PagedResponse<ProductSummaryDto>>>("/admin/products", { params }).then((r) => r.data.data),

  getProduct: (id: number) =>
    apiClient.get<ApiResponse<ProductDetailDto>>(`/admin/products/${id}`).then((r) => r.data.data),

  createProduct: (payload: Record<string, unknown>) =>
    apiClient.post<ApiResponse<ProductDetailDto>>("/admin/products", payload).then((r) => r.data.data),

  updateProduct: (id: number, payload: Record<string, unknown>) =>
    apiClient.put<ApiResponse<ProductDetailDto>>(`/admin/products/${id}`, payload).then((r) => r.data.data),

  togglePublish: (id: number, published: boolean) =>
    apiClient.patch<ApiResponse<ProductDetailDto>>(`/admin/products/${id}/publish`, { published }).then((r) => r.data.data),

  deleteProduct: (id: number, permanent = false) =>
    apiClient.delete<ApiResponse<void>>(`/admin/products/${id}`, { params: { permanent } }).then((r) => r.data),

  uploadSingleMedia: (
    productId: number,
    file: File,
    opts: {
      variantId?: number | null;
      altText?: string;
      isPrimary?: boolean;
      signal?: AbortSignal;
      onProgress?: (pct: number) => void;
    }
  ) => {
    const fd = new FormData();
    fd.append("file", file);
    return apiClient.post<ApiResponse<ProductMediaDto>>(`/admin/products/${productId}/media`, fd, {
      params: {
        variantId: opts.variantId ?? undefined,
        altText: opts.altText || undefined,
        isPrimary: opts.isPrimary ?? undefined,
      },
      headers: { "Content-Type": "multipart/form-data" },
      signal: opts.signal,
      timeout: 300000,
      onUploadProgress: (evt) => {
        if (evt.total && opts.onProgress) {
          opts.onProgress(Math.min(100, Math.round((evt.loaded * 100) / evt.total)));
        }
      },
    }).then((r) => r.data.data);
  },

  reorderMedia: (productId: number, mediaIds: number[]) =>
    apiClient.put<ApiResponse<ProductMediaDto[]>>(`/admin/products/${productId}/media/reorder`, { mediaIds }).then((r) => r.data.data),

  setPrimaryMedia: (productId: number, mediaId: number) =>
    apiClient.patch<ApiResponse<ProductMediaDto>>(`/admin/products/${productId}/media/${mediaId}/primary`).then((r) => r.data.data),

  replaceMedia: (productId: number, mediaId: number, file: File) => {
    const fd = new FormData();
    fd.append("file", file);
    return apiClient.put<ApiResponse<ProductMediaDto>>(`/admin/products/${productId}/media/${mediaId}`, fd, {
      headers: { "Content-Type": "multipart/form-data" },
    }).then((r) => r.data.data);
  },

  linkMediaVariant: (productId: number, mediaId: number, variantId: number | null) =>
    apiClient.patch<ApiResponse<ProductMediaDto>>(`/admin/products/${productId}/media/${mediaId}/variant`, null, {
      params: { variantId: variantId ?? undefined },
    }).then((r) => r.data.data),

  deleteMedia: (productId: number, mediaId: number) =>
    apiClient.delete<ApiResponse<void>>(`/admin/products/${productId}/media/${mediaId}`).then((r) => r.data),

  listCategories: () =>
    apiClient.get<ApiResponse<CategoryDto[]>>("/admin/categories").then((r) => r.data.data),

  createCategory: (payload: Record<string, unknown>) =>
    apiClient.post<ApiResponse<CategoryDto>>("/admin/categories", payload).then((r) => r.data.data),

  updateCategory: (id: number, payload: Record<string, unknown>) =>
    apiClient.put<ApiResponse<CategoryDto>>(`/admin/categories/${id}`, payload).then((r) => r.data.data),

  uploadCategoryImage: (id: number, file: File) => {
    const fd = new FormData();
    fd.append("file", file);
    return apiClient.post<ApiResponse<CategoryDto>>(`/admin/categories/${id}/image`, fd, {
      headers: { "Content-Type": "multipart/form-data" },
    }).then((r) => r.data.data);
  },

  deleteCategory: (id: number) =>
    apiClient.delete<ApiResponse<void>>(`/admin/categories/${id}`).then((r) => r.data),

  listInventory: (q = "", page = 0, size = 20) =>
    apiClient.get<ApiResponse<PagedResponse<Record<string, unknown>>>>("/admin/inventory", { params: { q, page, size } }).then((r) => r.data.data),

  adjustInventory: (id: number, payload: { quantityDelta: number; lowStockThreshold?: number; notes?: string }) =>
    apiClient.patch<ApiResponse<Record<string, unknown>>>(`/admin/inventory/${id}/adjust`, payload).then((r) => r.data.data),

  listOrders: (params: { q?: string; orderStatus?: string; paymentStatus?: string; page?: number; size?: number }) =>
    apiClient.get<ApiResponse<PagedResponse<OrderSummaryDto>>>("/admin/orders", { params }).then((r) => r.data.data),

  getOrder: (orderNumber: string) =>
    apiClient.get<ApiResponse<OrderDetailDto>>(`/admin/orders/${orderNumber}`).then((r) => r.data.data),

  updateOrderStatus: (orderNumber: string, payload: { orderStatus: string; notes?: string }) =>
    apiClient.patch<ApiResponse<OrderDetailDto>>(`/admin/orders/${orderNumber}/status`, payload).then((r) => r.data.data),

  updateShipment: (orderNumber: string, payload: Record<string, unknown>) =>
    apiClient.put<ApiResponse<OrderDetailDto>>(`/admin/orders/${orderNumber}/shipment`, payload).then((r) => r.data.data),

  initiateRefund: (orderNumber: string, payload: { amount?: number; reason: string }) =>
    apiClient.post<ApiResponse<RefundDto>>(`/admin/orders/${orderNumber}/refund`, payload).then((r) => r.data.data),

  listReturns: (page = 0) =>
    apiClient.get<ApiResponse<PagedResponse<ReturnDto>>>("/admin/returns", { params: { page } }).then((r) => r.data.data),

  resolveReturn: (id: number, payload: { status: string; adminNotes?: string; issueFullRefund: boolean }) =>
    apiClient.patch<ApiResponse<ReturnDto>>(`/admin/returns/${id}`, payload).then((r) => r.data.data),

  listCustomers: (q = "", page = 0) =>
    apiClient.get<ApiResponse<PagedResponse<UserDto>>>("/admin/customers", { params: { q, page } }).then((r) => r.data.data),

  toggleCustomerStatus: (id: number, enabled: boolean) =>
    apiClient.patch<ApiResponse<UserDto>>(`/admin/customers/${id}/status`, { enabled }).then((r) => r.data.data),

  updateCustomerRoles: (id: number, roles: string[]) =>
    apiClient.put<ApiResponse<UserDto>>(`/admin/customers/${id}/roles`, { roles }).then((r) => r.data.data),

  listReviews: (params: { status?: string; onlyReported?: boolean; page?: number }) =>
    apiClient.get<ApiResponse<PagedResponse<ReviewDto>>>("/admin/reviews", { params }).then((r) => r.data.data),

  moderateReview: (id: number, payload: { status?: string; adminReply?: string }) =>
    apiClient.patch<ApiResponse<ReviewDto>>(`/admin/reviews/${id}`, payload).then((r) => r.data.data),

  deleteReview: (id: number) =>
    apiClient.delete<ApiResponse<void>>(`/admin/reviews/${id}`).then((r) => r.data),

  listCoupons: (page = 0) =>
    apiClient.get<ApiResponse<PagedResponse<Record<string, unknown>>>>("/admin/coupons", { params: { page } }).then((r) => r.data.data),

  createCoupon: (payload: Record<string, unknown>) =>
    apiClient.post<ApiResponse<Record<string, unknown>>>("/admin/coupons", payload).then((r) => r.data.data),

  deleteCoupon: (id: number) =>
    apiClient.delete<ApiResponse<void>>(`/admin/coupons/${id}`).then((r) => r.data),

  listBanners: () =>
    apiClient.get<ApiResponse<BannerDto[]>>("/admin/cms/banners").then((r) => r.data.data),

  createBanner: (banner: Record<string, unknown>, image: File, mobileImage?: File) => {
    const fd = new FormData();
    fd.append("banner", new Blob([JSON.stringify(banner)], { type: "application/json" }));
    fd.append("image", image);
    if (mobileImage) fd.append("mobileImage", mobileImage);
    return apiClient.post<ApiResponse<BannerDto>>("/admin/cms/banners", fd, {
      headers: { "Content-Type": "multipart/form-data" },
    }).then((r) => r.data.data);
  },

  deleteBanner: (id: number) =>
    apiClient.delete<ApiResponse<void>>(`/admin/cms/banners/${id}`).then((r) => r.data),

  listSections: () =>
    apiClient.get<ApiResponse<Array<{ id: number; sectionKey: string; title: string; subtitle?: string; displayOrder: number; maxItems: number; active: boolean }>>>("/admin/cms/sections").then((r) => r.data.data),

  updateSection: (sectionKey: string, payload: Record<string, unknown>) =>
    apiClient.put<ApiResponse<Record<string, unknown>>>(`/admin/cms/sections/${sectionKey}`, payload).then((r) => r.data.data),

  getSettings: () =>
    apiClient.get<ApiResponse<{ settings: Record<string, string>; razorpayConfigured: boolean; gcsConfigured: boolean; smtpEnabled: boolean; paymentMode: string }>>("/admin/settings").then((r) => r.data.data),

  updateSettings: (updates: Record<string, string>) =>
    apiClient.put<ApiResponse<Record<string, unknown>>>("/admin/settings", updates).then((r) => r.data.data),

  uploadLogo: (file: File) => {
    const fd = new FormData();
    fd.append("file", file);
    return apiClient.post<ApiResponse<{ logoUrl: string }>>("/admin/settings/logo", fd, {
      headers: { "Content-Type": "multipart/form-data" },
    }).then((r) => r.data.data);
  },

  updateShippingConfig: (payload: { flatRate: number; freeShippingThreshold: number; estimatedDays: string }) =>
    apiClient.put<ApiResponse<Record<string, unknown>>>("/admin/shipping/config", payload).then((r) => r.data.data),

  listAuditLogs: (page = 0) =>
    apiClient.get<ApiResponse<PagedResponse<Record<string, unknown>>>>("/admin/audit-logs", { params: { page } }).then((r) => r.data.data),

  listContactMessages: (page = 0) =>
    apiClient.get<ApiResponse<PagedResponse<Record<string, unknown>>>>("/admin/contact-messages", { params: { page } }).then((r) => r.data.data),

  exportReportCsv: (type: string) =>
    apiClient.get<string>("/admin/reports/export", { params: { type }, responseType: "text" as never }).then((r) => r.data),
};
