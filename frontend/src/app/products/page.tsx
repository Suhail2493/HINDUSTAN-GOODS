import React, { Suspense } from "react";
import type { Metadata } from "next";
import { ProductCatalogView } from "@/components/products/ProductCatalogView";

export const metadata: Metadata = {
  title: "Shop All Products",
  description: "Browse our full collection of curated physical goods with filter and search options.",
  alternates: { canonical: "/products" },
};

export default function ProductsPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-7xl px-4 py-12 text-sm text-ink-muted">Loading catalog...</div>}>
      <ProductCatalogView
        heading="All Products"
        subheading="Crafted essentials across audio, carry, home lighting, and workspace gear."
      />
    </Suspense>
  );
}
