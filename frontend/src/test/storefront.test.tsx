import React from "react";
import { describe, it, expect, vi, beforeEach } from "vitest";
import { render, screen, fireEvent, waitFor } from "@testing-library/react";
import { adminProductSchema, loginSchema, registerSchema, addressSchema, contactSchema } from "@/schemas";
import { ProductCard } from "@/components/products/ProductCard";
import { Navbar } from "@/components/layout/Navbar";
import { AboutFounderSection } from "@/components/store/AboutFounderSection";
import { HeroBannerSlider } from "@/components/store/HeroBannerSlider";
import { ContactForm } from "@/components/store/ContactForm";
import CheckoutPage from "@/app/checkout/page";
import LoginPage from "@/app/login/page";
import RegisterPage from "@/app/register/page";
import { extractErrorMessage } from "@/lib/api";
import { AxiosError } from "axios";
import { ImageCropResizeEditor } from "@/components/admin/ImageCropResizeEditor";
import AdminHomepagePage from "@/app/admin/homepage/page";
import { MultiMediaUploader } from "@/components/admin/MultiMediaUploader";
import AdminLayout from "@/app/admin/layout";
import type { ProductMediaDto, ProductSummaryDto } from "@/types";

const mockPush = vi.fn();
const mockReplace = vi.fn();

vi.mock("next/navigation", () => ({
  useRouter: () => ({ push: mockPush, replace: mockReplace }),
  usePathname: () => "/admin",
  useSearchParams: () => new URLSearchParams(),
}));

const mockAddToCart = vi.fn().mockResolvedValue(undefined);
vi.mock("@/contexts/CartContext", () => ({
  useCart: () => ({
    cart: null,
    loading: false,
    addToCart: mockAddToCart,
    updateQuantity: vi.fn(),
    removeItem: vi.fn(),
    applyCoupon: vi.fn(),
    refreshCart: vi.fn(),
  }),
}));

const mockNotify = vi.fn();
vi.mock("@/contexts/ToastContext", () => ({
  useToast: () => ({ notify: mockNotify }),
}));

let mockAuthUser: {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  roles: string[];
} | null = null;

vi.mock("@/contexts/AuthContext", () => ({
  useAuth: () => ({
    user: mockAuthUser,
    loading: false,
    logout: vi.fn().mockResolvedValue(undefined),
    setSession: vi.fn(),
    refreshUser: vi.fn(),
  }),
}));

const mockUploadSingleMedia = vi.fn();
const mockSetPrimaryMedia = vi.fn();
const mockReorderMedia = vi.fn();
const mockDeleteMedia = vi.fn();
const mockListBanners = vi.fn().mockResolvedValue([]);
const mockListSections = vi.fn().mockResolvedValue([]);
const mockCreateBanner = vi.fn().mockResolvedValue({
  id: 1,
  title: "Test Banner",
  placement: "PROMO",
  imageUrl: "http://localhost:8080/api/v1/media/local/banners/test.jpg",
  displayOrder: 0,
  active: true,
});

const mockSubmitContact = vi.fn().mockResolvedValue({ success: true, message: "Thank you!" });
const mockGetShippingConfig = vi.fn().mockResolvedValue({ flatRate: 99, freeShippingThreshold: 1499, estimatedDays: "3-5 days" });
const mockListAddresses = vi.fn().mockResolvedValue([]);
const mockLogin = vi.fn();
const mockRegister = vi.fn();

vi.mock("@/services", () => ({
  authService: {
    login: (...args: unknown[]) => mockLogin(...args),
    register: (...args: unknown[]) => mockRegister(...args),
  },
  adminService: {
    uploadSingleMedia: (...args: unknown[]) => mockUploadSingleMedia(...args),
    setPrimaryMedia: (...args: unknown[]) => mockSetPrimaryMedia(...args),
    reorderMedia: (...args: unknown[]) => mockReorderMedia(...args),
    deleteMedia: (...args: unknown[]) => mockDeleteMedia(...args),
    listBanners: (...args: unknown[]) => mockListBanners(...args),
    listSections: (...args: unknown[]) => mockListSections(...args),
    createBanner: (...args: unknown[]) => mockCreateBanner(...args),
  },
  catalogService: {
    submitContact: (...args: unknown[]) => mockSubmitContact(...args),
    getShippingConfig: (...args: unknown[]) => mockGetShippingConfig(...args),
    listCategories: vi.fn().mockResolvedValue([]),
    suggestions: vi.fn().mockResolvedValue({ products: [], brands: [] }),
  },
  accountService: {
    listAddresses: (...args: unknown[]) => mockListAddresses(...args),
  },
  checkoutService: {},
}));

describe("Zod Form Validation Schemas", () => {
  it("validates login, register, address, and product schemas", () => {
    expect(loginSchema.safeParse({ email: "bad", password: "" }).success).toBe(false);
    expect(loginSchema.safeParse({ email: "user@example.com", password: "Password123!" }).success).toBe(true);

    expect(registerSchema.safeParse({
      firstName: "A",
      lastName: "B",
      email: "user@example.com",
      password: "123",
    }).success).toBe(false);

    expect(addressSchema.safeParse({
      label: "Home",
      fullName: "Aarav Mehta",
      phone: "9876543210",
      addressLine1: "221B Residency Road",
      city: "Bengaluru",
      state: "Karnataka",
      postalCode: "560025",
      country: "India",
      isDefault: true,
    }).success).toBe(true);

    expect(adminProductSchema.safeParse({
      categoryId: 1,
      name: "Leather Wallet",
      sku: "WAL-001",
      regularPrice: 1500,
      discountedPrice: 1200,
    }).success).toBe(true);

    // Invalid phone & invalid Indian PIN rejected
    expect(addressSchema.safeParse({
      label: "Home",
      fullName: "Aarav Mehta",
      phone: "123",
      addressLine1: "221B Residency Road",
      city: "Bengaluru",
      state: "Karnataka",
      postalCode: "01234",
      country: "India",
    }).success).toBe(false);

    // Discounted price >= regular price rejected
    expect(adminProductSchema.safeParse({
      categoryId: 1,
      name: "Leather Wallet",
      sku: "WAL-001",
      regularPrice: 1500,
      discountedPrice: 1600,
    }).success).toBe(false);

    // Contact schema validation
    expect(contactSchema.safeParse({
      name: "",
      email: "bad",
      phone: "12",
      subject: "Hi",
      message: "short",
    }).success).toBe(false);
    expect(contactSchema.safeParse({
      name: "Kamraan",
      email: "kamraan@example.com",
      phone: "+91 98765 43210",
      subject: "Order status",
      message: "Checking when my order will arrive please.",
    }).success).toBe(true);
  });
});

describe("ProductCard Component", () => {
  it("renders product info, discount badge, and triggers addToCart", () => {
    const product: ProductSummaryDto = {
      id: 10,
      name: "Studio Headphones",
      slug: "studio-headphones",
      sku: "AUD-10",
      brand: "Hindustan Goods",
      categoryId: 1,
      categoryName: "Audio",
      categorySlug: "audio",
      regularPrice: 5000,
      discountedPrice: 4000,
      effectivePrice: 4000,
      discountPercentage: 20,
      averageRating: 4.8,
      reviewCount: 12,
      totalSold: 30,
      stockQuantity: 15,
      inStock: true,
      isFeatured: true,
      isBestseller: true,
      isTrending: true,
      isNewArrival: false,
      published: true,
      primaryImageUrl: "https://storage.googleapis.com/bucket/products/headphones.jpg",
      primaryThumbnailUrl: "https://storage.googleapis.com/bucket/products/thumbs/headphones.jpg",
    };

    render(<ProductCard product={product} />);
    expect(screen.getByText("Studio Headphones")).toBeInTheDocument();
    expect(screen.getByText("-20%")).toBeInTheDocument();
    expect(screen.getByText("Bestseller")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: /Add Studio Headphones to bag/i }));
    expect(mockAddToCart).toHaveBeenCalledWith(10, null, 1);
  });
});

describe("Admin RBAC Guard", () => {
  beforeEach(() => {
    mockNotify.mockClear();
  });

  it("blocks regular CUSTOMER from admin dashboard", () => {
    mockAuthUser = {
      id: 1,
      firstName: "Riya",
      lastName: "Shah",
      email: "riya@example.com",
      roles: ["CUSTOMER"],
    };

    render(
      <AdminLayout>
        <div>Secret Admin Content</div>
      </AdminLayout>
    );
    expect(screen.getByText("Admin Access Required")).toBeInTheDocument();
    expect(screen.queryByText("Secret Admin Content")).not.toBeInTheDocument();
  });

  it("allows INVENTORY_MANAGER to access permitted admin navigation", () => {
    mockAuthUser = {
      id: 2,
      firstName: "Kabir",
      lastName: "Rao",
      email: "kabir@example.com",
      roles: ["INVENTORY_MANAGER"],
    };

    render(
      <AdminLayout>
        <div>Inventory Workspace</div>
      </AdminLayout>
    );
    expect(screen.getByText("Inventory Workspace")).toBeInTheDocument();
    expect(screen.getByText("Products & Media")).toBeInTheDocument();
    expect(screen.queryByText("Store Settings")).not.toBeInTheDocument();
  });
});

describe("MultiMediaUploader Component", () => {
  it("validates unsupported files and handles multi-file upload + setPrimary", async () => {
    const existingMedia: ProductMediaDto[] = [
      {
        id: 101,
        productId: 5,
        variantId: null,
        storageProvider: "GCS",
        objectKey: "products/a.png",
        publicUrl: "https://storage.googleapis.com/b/products/a.png",
        mediaType: "IMAGE",
        mimeType: "image/png",
        originalFilename: "a.png",
        fileSize: 2048,
        displayOrder: 0,
        isPrimary: true,
        createdAt: new Date().toISOString(),
      },
      {
        id: 102,
        productId: 5,
        variantId: null,
        storageProvider: "GCS",
        objectKey: "products/b.png",
        publicUrl: "https://storage.googleapis.com/b/products/b.png",
        mediaType: "IMAGE",
        mimeType: "image/png",
        originalFilename: "b.png",
        fileSize: 2048,
        displayOrder: 1,
        isPrimary: false,
        createdAt: new Date().toISOString(),
      },
    ];

    const onMediaChange = vi.fn();
    mockUploadSingleMedia.mockResolvedValue({
      ...existingMedia[1],
      id: 103,
      originalFilename: "c.png",
      isPrimary: false,
    });
    mockSetPrimaryMedia.mockResolvedValue({ ...existingMedia[1], isPrimary: true });

    // JSDOM URL.createObjectURL / revokeObjectURL stubs
    global.URL.createObjectURL = vi.fn(() => "blob:preview");
    global.URL.revokeObjectURL = vi.fn();

    const { container } = render(
      <MultiMediaUploader
        productId={5}
        variants={[]}
        media={existingMedia}
        onMediaChange={onMediaChange}
      />
    );

    const fileInput = container.querySelector('input[type="file"][multiple]') as HTMLInputElement;
    const badFile = new File(["mz"], "virus.exe", { type: "application/x-msdownload" });
    const goodFile = new File(["pngbytes"], "c.png", { type: "image/png" });

    fireEvent.change(fileInput, { target: { files: [badFile, goodFile] } });

    await waitFor(() => {
      expect(mockUploadSingleMedia).toHaveBeenCalledTimes(1);
    });
    expect(screen.getByText(/Unsupported extension \.exe/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Set as primary" }));
    await waitFor(() => {
      expect(mockSetPrimaryMedia).toHaveBeenCalledWith(5, 102);
    });

    const originalFetch = global.fetch;
    global.fetch = vi.fn().mockResolvedValue({
      ok: true,
      blob: async () => new Blob(["png"], { type: "image/png" }),
    } as Response);
    try {
      const cropButtons = screen.getAllByRole("button", { name: "Crop & adjust image" });
      expect(cropButtons.length).toBeGreaterThanOrEqual(1);
      fireEvent.click(cropButtons[0]);
      expect(await screen.findByRole("dialog", { name: /Crop and adjust product image/i })).toBeInTheDocument();
      expect(screen.getByRole("button", { name: /Apply Crop & Resize/i })).toBeInTheDocument();
    } finally {
      global.fetch = originalFetch;
    }
  });
});

describe("AboutFounderSection Component", () => {
  it("renders Kamraan's portrait, introduction, and optional about link", () => {
    render(<AboutFounderSection showAboutLink />);
    expect(screen.getByText("About the Founder")).toBeInTheDocument();
    expect(screen.getByText("Hello, I'm Kamraan!")).toBeInTheDocument();
    expect(screen.getByAltText("Kamraan — Founder")).toHaveAttribute(
      "src",
      "/images/founder-kamraan.jpg"
    );
    expect(
      screen.getByText(/Everyone deserves quality products, fair prices, and a shopping experience they can trust\./i)
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /Read More About Us/i })).toHaveAttribute("href", "/about");
  });
});

describe("ImageCropResizeEditor Component", () => {
  it("renders crop presets, zoom, and locked-aspect resize controls", () => {
    global.URL.createObjectURL = vi.fn(() => "blob:banner-preview");
    global.URL.revokeObjectURL = vi.fn();

    const sampleFile = new File(["img"], "banner.jpg", { type: "image/jpeg" });
    const onApply = vi.fn();

    render(<ImageCropResizeEditor file={sampleFile} defaultPreset="promo" onApply={onApply} />);

    expect(screen.getByText("Crop & Resize Image")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Promo (16:9)" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Hero (4:3)" })).toBeInTheDocument();

    const widthInput = screen.getByLabelText("Width (px)") as HTMLInputElement;
    const heightInput = screen.getByLabelText("Height (px)") as HTMLInputElement;
    fireEvent.change(widthInput, { target: { value: "1600" } });
    expect(widthInput.value).toBe("1600");
    expect(heightInput.value).toBe("900");
  });
});

describe("AdminHomepagePage Banner Upload & Cropper Integration", () => {
  it("opens Crop & Resize editor on file selection and publishes banner", async () => {
    global.URL.createObjectURL = vi.fn(() => "blob:banner-preview");
    global.URL.revokeObjectURL = vi.fn();
    mockCreateBanner.mockClear();

    const { container } = render(<AdminHomepagePage />);

    const titleInput = screen.getByPlaceholderText("Banner / Slide Title");
    fireEvent.change(titleInput, { target: { value: "Festive Sale" } });

    const fileInput = container.querySelector('input[type="file"]') as HTMLInputElement;
    const bannerFile = new File(["jpgbytes"], "festive.jpg", { type: "image/jpeg" });
    fireEvent.change(fileInput, { target: { files: [bannerFile] } });

    expect(await screen.findByText("Crop & Resize Image")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: /Upload & Publish Banner/i }));
    await waitFor(() => {
      expect(mockCreateBanner).toHaveBeenCalledTimes(1);
    });
    expect(mockCreateBanner.mock.calls[0][0]).toMatchObject({
      title: "Festive Sale",
      placement: "HERO",
      active: true,
    });
  });

  it("queues multiple slides (images + video) and publishes all in sequence", async () => {
    global.URL.createObjectURL = vi.fn(() => "blob:slide-preview");
    global.URL.revokeObjectURL = vi.fn();
    mockCreateBanner.mockClear();

    const { container } = render(<AdminHomepagePage />);

    const titleInput = screen.getByPlaceholderText("Banner / Slide Title");
    fireEvent.change(titleInput, { target: { value: "New Collection" } });

    const fileInput = container.querySelector('input[type="file"]') as HTMLInputElement;
    const img1 = new File(["img1"], "slide1.jpg", { type: "image/jpeg" });
    const img2 = new File(["img2"], "slide2.png", { type: "image/png" });
    const vid1 = new File(["mp4"], "promo.mp4", { type: "video/mp4" });
    fireEvent.change(fileInput, { target: { files: [img1, img2, vid1] } });

    expect(await screen.findByText("Selected Slides / Media (3)")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: /Upload & Publish 3 Slides/i }));
    await waitFor(() => {
      expect(mockCreateBanner).toHaveBeenCalledTimes(3);
    });
    expect(mockCreateBanner.mock.calls[0][0]).toMatchObject({ title: "New Collection (1)" });
    expect(mockCreateBanner.mock.calls[1][0]).toMatchObject({ title: "New Collection (2)" });
    expect(mockCreateBanner.mock.calls[2][0]).toMatchObject({ title: "New Collection (3)" });
  });
});

describe("HeroBannerSlider Component", () => {
  it("renders multiple slides and advances on Next Slide click", () => {
    render(
      <HeroBannerSlider
        banners={[
          {
            id: 1,
            title: "First Slide",
            subtitle: "Slide one subtitle",
            placement: "HERO",
            imageUrl: "/images/slide1.jpg",
            displayOrder: 0,
            active: true,
          },
          {
            id: 2,
            title: "Second Video Slide",
            subtitle: "Slide two video",
            placement: "HERO",
            imageUrl: "/api/v1/media/local/banners/demo.mp4",
            displayOrder: 1,
            active: true,
          },
        ]}
      />
    );

    expect(screen.getByText("First Slide")).toBeInTheDocument();
    expect(screen.getByText("1 / 2")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Next slide" }));
    expect(screen.getByText("Second Video Slide")).toBeInTheDocument();
    expect(screen.getByText("2 / 2")).toBeInTheDocument();
  });
});

describe("ContactForm & Empty Cart Checkout Guard", () => {
  it("prevents empty contact form submit and submits valid inquiries", async () => {
    mockSubmitContact.mockClear();
    render(<ContactForm />);

    fireEvent.click(screen.getByRole("button", { name: /Send Message/i }));
    expect(await screen.findByText(/Name must be at least 2 characters/i)).toBeInTheDocument();
    expect(mockSubmitContact).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/Full Name/i), { target: { value: "Kamraan Ansari" } });
    fireEvent.change(screen.getByLabelText(/Email Address/i), { target: { value: "kamraan@example.com" } });
    fireEvent.change(screen.getByLabelText(/Phone Number/i), { target: { value: "+91 98765 43210" } });
    fireEvent.change(screen.getByLabelText(/Subject/i), { target: { value: "Order Delivery" } });
    fireEvent.change(screen.getByLabelText(/Message/i), { target: { value: "Please confirm my shipping timeline for Bengaluru." } });

    fireEvent.click(screen.getByRole("button", { name: /Send Message/i }));
    await waitFor(() => {
      expect(mockSubmitContact).toHaveBeenCalledTimes(1);
    });
    expect(await screen.findByText(/Thank you for contacting Hindustan Goods!/i)).toBeInTheDocument();
  });

  it("blocks checkout when signed-in customer has an empty shopping bag", async () => {
    mockAuthUser = {
      id: 99,
      firstName: "Aarav",
      lastName: "Sharma",
      email: "aarav@example.com",
      roles: ["CUSTOMER"],
    };

    render(<CheckoutPage />);
    expect(await screen.findByText(/Your shopping bag is empty/i)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Pay .* via Razorpay/i })).not.toBeInTheDocument();
  });
});

describe("Auth Error Handling & Timeouts", () => {
  it("formats timeout and network errors clearly in extractErrorMessage", () => {
    const timeoutErr = new AxiosError("timeout of 45000ms exceeded", "ECONNABORTED");
    expect(extractErrorMessage(timeoutErr)).toMatch(/took too long to respond/i);

    const networkErr = new AxiosError("Network Error", "ERR_NETWORK");
    expect(extractErrorMessage(networkErr)).toMatch(/Unable to reach the backend server/i);
  });

  it("shows inline error alert on LoginPage when login fails", async () => {
    mockLogin.mockRejectedValueOnce(new AxiosError("timeout of 45000ms exceeded", "ECONNABORTED"));
    render(<LoginPage />);

    fireEvent.change(screen.getByLabelText(/Email Address/i), { target: { value: "user@example.com" } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: "Secret123!" } });
    fireEvent.click(screen.getByRole("button", { name: /Sign In/i }));

    expect(await screen.findByRole("alert")).toHaveTextContent(/took too long to respond/i);
  });

  it("shows inline error alert on RegisterPage when registration fails", async () => {
    mockRegister.mockRejectedValueOnce(new AxiosError("Network Error", "ERR_NETWORK"));
    render(<RegisterPage />);

    fireEvent.change(screen.getByLabelText(/First Name/i), { target: { value: "Suhail" } });
    fireEvent.change(screen.getByLabelText(/Last Name/i), { target: { value: "Ansari" } });
    fireEvent.change(screen.getByLabelText(/Email Address/i), { target: { value: "suhail@example.com" } });
    fireEvent.change(screen.getByLabelText(/Password/i), { target: { value: "StrongPass123!" } });
    fireEvent.click(screen.getByRole("button", { name: /Create Account/i }));

    expect(await screen.findByText(/Unable to reach the backend server/i)).toBeInTheDocument();
  });
});

describe("Navbar Mobile Drawer", () => {
  it("renders mobile drawer outside header (not clipped by backdrop-blur), locks scroll, and closes on Escape", async () => {
    const { container } = render(<Navbar />);
    expect(document.body.style.overflow).toBe("");

    fireEvent.click(screen.getByRole("button", { name: /Open navigation menu/i }));

    const dialog = await screen.findByRole("dialog", { name: /Browse store navigation/i });
    const header = container.querySelector("header");
    expect(header).not.toBeNull();
    expect(header!.contains(dialog)).toBe(false);
    expect(document.body.style.overflow).toBe("hidden");

    fireEvent.keyDown(window, { key: "Escape" });
    expect(screen.queryByRole("dialog", { name: /Browse store navigation/i })).not.toBeInTheDocument();
    expect(document.body.style.overflow).toBe("");
  });
});
