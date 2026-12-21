import React, { Suspense } from "react";
import type { Metadata } from "next";
import { ProductCatalogView } from "@/components/products/ProductCatalogView";
import type { CategoryDto } from "@/types";

const API_URL = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080/api/v1";

async function fetchCategory(slug: string): Promise<CategoryDto | null> {
  try {
    const res = await fetch(`${API_URL}/categories/${slug}`, {
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) return null;
    const json = await res.json();
    return json.data as CategoryDto;
  } catch {
    return null;
  }
}

export async function generateMetadata({
  params,
}: {
  params: Promise<{ slug: string }>;
}): Promise<Metadata> {
  const { slug } = await params;
  const cat = await fetchCategory(slug);
  const title = cat?.metaTitle || cat?.name || "Category";
  const description = cat?.metaDescription || cat?.description || `Explore ${title} products.`;
  return {
    title,
    description,
    alternates: { canonical: `/category/${slug}` },
    openGraph: { title, description, url: `/category/${slug}` },
  };
}

export default async function CategoryPage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = await params;
  const cat = await fetchCategory(slug);

  return (
    <Suspense fallback={<div className="mx-auto max-w-7xl px-4 py-12 text-sm text-ink-muted">Loading category...</div>}>
      <ProductCatalogView
        fixedCategorySlug={slug}
        heading={cat?.name || "Category"}
        subheading={cat?.description}
      />
    </Suspense>
  );
}
