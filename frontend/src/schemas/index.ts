import { z } from "zod";

export const loginSchema = z.object({
  email: z.string().email("Enter a valid email address"),
  password: z.string().min(1, "Password is required"),
});

export const registerSchema = z.object({
  firstName: z.string().trim().min(2, "First name must be at least 2 characters").max(80),
  lastName: z.string().trim().min(2, "Last name must be at least 2 characters").max(80),
  email: z.string().email("Enter a valid email address"),
  phone: z.string().trim().max(30).optional().or(z.literal("")),
  password: z.string().min(8, "Password must be at least 8 characters").max(100),
});

export const addressSchema = z
  .object({
    label: z.string().trim().min(1).max(50).default("Home"),
    fullName: z.string().trim().min(2, "Full name is required").max(160),
    phone: z
      .string()
      .trim()
      .regex(/^[0-9+\-\s()]{10,20}$/, "Enter a valid 10–15 digit phone number")
      .refine((v) => v.replace(/\D/g, "").length >= 10, "Phone number must have at least 10 digits"),
    addressLine1: z.string().trim().min(4, "Street address is required").max(255),
    addressLine2: z.string().trim().max(255).optional().or(z.literal("")),
    city: z.string().trim().min(2, "City is required").max(100),
    state: z.string().trim().min(2, "State is required").max(100),
    postalCode: z.string().trim().min(4, "PIN / Postal code is required").max(20),
    country: z.string().trim().min(2).max(80).default("India"),
    isDefault: z.boolean().default(false),
  })
  .refine(
    (d) => {
      if (d.country.trim().toLowerCase() === "india") {
        return /^[1-9][0-9]{5}$/.test(d.postalCode.trim());
      }
      return /^[A-Za-z0-9\-\s]{4,10}$/.test(d.postalCode.trim());
    },
    {
      message: "Enter a valid 6-digit PIN code",
      path: ["postalCode"],
    }
  );

export const reviewSchema = z.object({
  rating: z.coerce.number().int().min(1).max(5),
  title: z.string().trim().min(3, "Review title is required").max(180),
  comment: z.string().trim().min(10, "Please share at least 10 characters").max(3000),
});

export const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, "Current password is required"),
    newPassword: z.string().min(8, "New password must be at least 8 characters").max(100),
    confirmPassword: z.string().min(8),
  })
  .refine((d) => d.newPassword === d.confirmPassword, {
    message: "Passwords do not match",
    path: ["confirmPassword"],
  });

export const contactSchema = z.object({
  name: z.string().trim().min(2, "Name must be at least 2 characters").max(120),
  email: z.string().trim().email("Enter a valid email address").max(190),
  phone: z
    .string()
    .trim()
    .regex(/^[0-9+\-\s()]{10,20}$/, "Enter a valid 10–15 digit phone number")
    .refine((v) => v.replace(/\D/g, "").length >= 10, "Phone number must have at least 10 digits"),
  subject: z.string().trim().min(3, "Subject must be at least 3 characters").max(180),
  message: z.string().trim().min(10, "Message must be at least 10 characters").max(3000),
  website: z.string().max(120).optional().or(z.literal("")),
});

export const adminProductSchema = z
  .object({
    categoryId: z.coerce.number().int().positive("Select a category"),
    name: z.string().trim().min(2, "Product name is required").max(220),
    slug: z.string().trim().max(250).optional().or(z.literal("")),
    sku: z.string().trim().min(2, "SKU is required").max(100),
    brand: z.string().trim().max(120).optional().or(z.literal("")),
    shortDescription: z.string().trim().max(500).optional().or(z.literal("")),
    description: z.string().optional().or(z.literal("")),
    specificationsJson: z.string().optional().or(z.literal("")),
    regularPrice: z.coerce.number().positive("Regular price must be positive"),
    discountedPrice: z.preprocess(
      (val) => (val === "" || val === null || val === undefined ? undefined : Number(val)),
      z.number().positive("Discounted price must be positive").optional()
    ),
    taxRate: z.coerce.number().min(0).max(100).default(18),
    initialStock: z.coerce.number().int().min(0).default(10),
    lowStockThreshold: z.coerce.number().int().min(0).default(5),
    isFeatured: z.boolean().default(false),
    isBestseller: z.boolean().default(false),
    isTrending: z.boolean().default(false),
    isNewArrival: z.boolean().default(true),
    published: z.boolean().default(true),
    metaTitle: z.string().trim().max(180).optional().or(z.literal("")),
    metaDescription: z.string().trim().max(320).optional().or(z.literal("")),
  })
  .refine(
    (d) => d.discountedPrice === undefined || d.discountedPrice < d.regularPrice,
    {
      message: "Discounted price must be less than regular price",
      path: ["discountedPrice"],
    }
  );
