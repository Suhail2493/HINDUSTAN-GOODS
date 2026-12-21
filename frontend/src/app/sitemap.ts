import type { MetadataRoute } from "next";

const API_URL = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080/api/v1";
const SITE_URL = process.env.NEXT_PUBLIC_SITE_URL || "http://localhost:3000";

export const dynamic = "force-dynamic";

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const entries: MetadataRoute.Sitemap = [
    { url: SITE_URL, changeFrequency: "daily", priority: 1.0 },
    { url: `${SITE_URL}/products`, changeFrequency: "daily", priority: 0.9 },
    { url: `${SITE_URL}/about`, changeFrequency: "monthly", priority: 0.6 },
    { url: `${SITE_URL}/contact`, changeFrequency: "monthly", priority: 0.4 },
    { url: `${SITE_URL}/policies`, changeFrequency: "monthly", priority: 0.4 },
  ];

  try {
    const [catRes, prodRes] = await Promise.all([
      fetch(`${API_URL}/categories`, { cache: "no-store", signal: AbortSignal.timeout(5000) }),
      fetch(`${API_URL}/products?size=60`, { cache: "no-store", signal: AbortSignal.timeout(5000) }),
    ]);

    if (catRes.ok) {
      const catJson = await catRes.json();
      const cats = (catJson.data || []) as Array<{ slug: string }>;
      cats.forEach((c) => {
        entries.push({
          url: `${SITE_URL}/category/${c.slug}`,
          changeFrequency: "weekly",
          priority: 0.8,
        });
      });
    }

    if (prodRes.ok) {
      const prodJson = await prodRes.json();
      const items = (prodJson.data?.items || []) as Array<{ slug: string }>;
      items.forEach((p) => {
        entries.push({
          url: `${SITE_URL}/products/${p.slug}`,
          changeFrequency: "weekly",
          priority: 0.85,
        });
      });
    }
  } catch {
    // Fallback gracefully if backend isn't reachable during static build
  }

  return entries;
}
