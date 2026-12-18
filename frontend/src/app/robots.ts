import type { MetadataRoute } from "next";

export default function robots(): MetadataRoute.Robots {
  const siteUrl = process.env.NEXT_PUBLIC_SITE_URL || "http://localhost:3000";
  return {
    rules: [
      {
        userAgent: "*",
        allow: ["/", "/products", "/category", "/about", "/contact", "/policies"],
        disallow: ["/admin", "/account", "/cart", "/checkout", "/login", "/register", "/forgot-password", "/reset-password", "/verify-email"],
      },
    ],
    sitemap: `${siteUrl}/sitemap.xml`,
  };
}
