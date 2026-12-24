"use client";

import React, { useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { SlidersHorizontal, X } from "lucide-react";
import { catalogService } from "@/services";
import type { CategoryDto, PagedResponse, ProductSummaryDto } from "@/types";
import { ProductCard } from "@/components/products/ProductCard";
import { Button, EmptyState, Pagination, Skeleton } from "@/components/common/ui";

export function ProductCatalogView({
  fixedCategorySlug,
  heading,
  subheading,
}: {
  fixedCategorySlug?: string;
  heading: string;
  subheading?: string;
}) {
  const router = useRouter();
  const searchParams = useSearchParams();

  const [data, setData] = useState<PagedResponse<ProductSummaryDto> | null>(null);
  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [brands, setBrands] = useState<string[]>([]);
  const [loading, setLoading] = useState(true);
  const [drawerOpen, setDrawerOpen] = useState(false);

  const q = searchParams.get("q") || "";
  const category = fixedCategorySlug || searchParams.get("category") || "";
  const subcategory = searchParams.get("subcategory") || "";
  const brand = searchParams.get("brand") || "";
  const minPrice = searchParams.get("minPrice") || "";
  const maxPrice = searchParams.get("maxPrice") || "";
  const minRating = searchParams.get("minRating") || "";
  const inStock = searchParams.get("inStock") || "";
  const discounted = searchParams.get("discounted") || "";
  const sort = searchParams.get("sort") || "newest";
  const page = Number(searchParams.get("page") || "0");

  useEffect(() => {
    catalogService.listCategories().then(setCategories).catch(() => undefined);
    catalogService.listBrands().then(setBrands).catch(() => undefined);
  }, []);

  useEffect(() => {
    setLoading(true);
    catalogService
      .listProducts({
        q: q || undefined,
        category: category || undefined,
        subcategory: subcategory || undefined,
        brand: brand || undefined,
        minPrice: minPrice || undefined,
        maxPrice: maxPrice || undefined,
        minRating: minRating || undefined,
        inStock: inStock === "true" ? true : undefined,
        discounted: discounted === "true" ? true : undefined,
        sort,
        page,
        size: 16,
      })
      .then(setData)
      .catch(() => setData(null))
      .finally(() => setLoading(false));
  }, [q, category, subcategory, brand, minPrice, maxPrice, minRating, inStock, discounted, sort, page]);

  const updateFilter = (updates: Record<string, string | null>) => {
    const next = new URLSearchParams(searchParams.toString());
    Object.entries(updates).forEach(([k, v]) => {
      if (!v) next.delete(k);
      else next.set(k, v);
    });
    if (!("page" in updates)) {
      next.delete("page");
    }
    const base = fixedCategorySlug ? `/category/${fixedCategorySlug}` : "/products";
    const qs = next.toString();
    router.push(qs ? `${base}?${qs}` : base);
  };

  const clearAllFilters = () => {
    router.push(fixedCategorySlug ? `/category/${fixedCategorySlug}` : "/products");
  };

  const selectedCategoryObj = categories.find((c) => c.slug === category);

  const FilterControls = (
    <div className="space-y-6">
      {!fixedCategorySlug && categories.length > 0 && (
        <div>
          <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-subtle">Category</h3>
          <div className="mt-2.5 space-y-1.5">
            <button
              type="button"
              onClick={() => updateFilter({ category: null, subcategory: null })}
              className={`block w-full rounded-lg px-2.5 py-1.5 text-left text-sm ${
                !category ? "bg-ink font-semibold text-white" : "text-ink-muted hover:bg-surface-muted"
              }`}
            >
              All Categories
            </button>
            {categories.map((c) => (
              <button
                key={c.id}
                type="button"
                onClick={() => updateFilter({ category: c.slug, subcategory: null })}
                className={`block w-full rounded-lg px-2.5 py-1.5 text-left text-sm ${
                  category === c.slug ? "bg-ink font-semibold text-white" : "text-ink-muted hover:bg-surface-muted"
                }`}
              >
                {c.name}
              </button>
            ))}
          </div>
        </div>
      )}

      {selectedCategoryObj && selectedCategoryObj.children.length > 0 && (
        <div>
          <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-subtle">Subcategory</h3>
          <div className="mt-2 space-y-1.5">
            {selectedCategoryObj.children.map((sub) => (
              <button
                key={sub.id}
                type="button"
                onClick={() => updateFilter({ subcategory: subcategory === sub.slug ? null : sub.slug })}
                className={`block w-full rounded-lg px-2.5 py-1.5 text-left text-sm ${
                  subcategory === sub.slug ? "bg-brand-100 font-semibold text-brand-900" : "text-ink-muted hover:bg-surface-muted"
                }`}
              >
                {sub.name}
              </button>
            ))}
          </div>
        </div>
      )}

      {brands.length > 0 && (
        <div>
          <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-subtle">Brand</h3>
          <select
            value={brand}
            onChange={(e) => updateFilter({ brand: e.target.value || null })}
            className="mt-2 h-10 w-full rounded-lg border border-surface-border bg-white px-3 text-sm"
            aria-label="Filter by brand"
          >
            <option value="">All Brands</option>
            {brands.map((b) => (
              <option key={b} value={b}>
                {b}
              </option>
            ))}
          </select>
        </div>
      )}

      <div>
        <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-subtle">Price Range (₹)</h3>
        <div className="mt-2 grid grid-cols-2 gap-2">
          <input
            type="number"
            min={0}
            placeholder="Min"
            value={minPrice}
            onChange={(e) => updateFilter({ minPrice: e.target.value || null })}
            className="h-10 w-full rounded-lg border border-surface-border px-2.5 text-sm"
            aria-label="Minimum price"
          />
          <input
            type="number"
            min={0}
            placeholder="Max"
            value={maxPrice}
            onChange={(e) => updateFilter({ maxPrice: e.target.value || null })}
            className="h-10 w-full rounded-lg border border-surface-border px-2.5 text-sm"
            aria-label="Maximum price"
          />
        </div>
      </div>

      <div>
        <h3 className="text-xs font-semibold uppercase tracking-wider text-ink-subtle">Customer Rating</h3>
        <select
          value={minRating}
          onChange={(e) => updateFilter({ minRating: e.target.value || null })}
          className="mt-2 h-10 w-full rounded-lg border border-surface-border bg-white px-3 text-sm"
          aria-label="Filter by minimum rating"
        >
          <option value="">Any Rating</option>
          <option value="4">4★ &amp; above</option>
          <option value="3">3★ &amp; above</option>
        </select>
      </div>

      <div className="space-y-2.5">
        <label className="flex cursor-pointer items-center gap-2 text-sm text-ink">
          <input
            type="checkbox"
            checked={inStock === "true"}
            onChange={(e) => updateFilter({ inStock: e.target.checked ? "true" : null })}
            className="h-4 w-4 rounded border-surface-border"
          />
          In Stock Only
        </label>
        <label className="flex cursor-pointer items-center gap-2 text-sm text-ink">
          <input
            type="checkbox"
            checked={discounted === "true"}
            onChange={(e) => updateFilter({ discounted: e.target.checked ? "true" : null })}
            className="h-4 w-4 rounded border-surface-border"
          />
          On Sale Only
        </label>
      </div>

      <Button variant="outline" size="sm" onClick={clearAllFilters} className="w-full">
        Reset All Filters
      </Button>
    </div>
  );

  return (
    <div className="mx-auto max-w-7xl px-3 py-6 sm:px-6 sm:py-8 lg:px-8">
      <div className="flex flex-col gap-4 border-b border-surface-border pb-5 sm:flex-row sm:items-end sm:justify-between sm:pb-6">
        <div className="min-w-0">
          <h1 className="font-serif text-2xl font-bold text-ink sm:text-3xl">
            {q ? `Search results for "${q}"` : heading}
          </h1>
          {subheading && <p className="mt-1 text-sm text-ink-muted">{subheading}</p>}
          {data && (
            <p className="mt-1 text-xs text-ink-subtle">
              Showing {data.items.length} of {data.totalElements} products
            </p>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setDrawerOpen(true)}
            className="inline-flex h-10 shrink-0 items-center gap-2 rounded-lg border border-surface-border bg-white px-3.5 text-sm font-medium text-ink lg:hidden"
          >
            <SlidersHorizontal className="h-4 w-4" />
            Filters
          </button>

          <select
            value={sort}
            onChange={(e) => updateFilter({ sort: e.target.value })}
            aria-label="Sort products"
            className="h-10 min-w-0 flex-1 rounded-lg border border-surface-border bg-white px-3 text-sm font-medium text-ink sm:flex-none"
          >
            <option value="newest">Sort: Newest</option>
            <option value="popularity">Sort: Popularity</option>
            <option value="price_asc">Price: Low to High</option>
            <option value="price_desc">Price: High to Low</option>
            <option value="rating">Top Rated</option>
          </select>
        </div>
      </div>

      <div className="mt-6 grid gap-6 sm:mt-8 sm:gap-8 lg:grid-cols-[240px_1fr]">
        <aside className="hidden lg:block">{FilterControls}</aside>

        <div className="min-w-0">
          {loading ? (
            <div className="grid grid-cols-2 gap-2.5 sm:gap-5 md:grid-cols-3 xl:grid-cols-4">
              {Array.from({ length: 8 }).map((_, i) => (
                <div key={i} className="space-y-3 rounded-2xl border border-surface-border p-3">
                  <Skeleton className="aspect-square w-full" />
                  <Skeleton className="h-4 w-3/4" />
                  <Skeleton className="h-4 w-1/2" />
                </div>
              ))}
            </div>
          ) : !data || data.items.length === 0 ? (
            <EmptyState
              title="No matching products found"
              description="Try adjusting your search keywords, brand, or price range to discover more items."
              action={<Button onClick={clearAllFilters}>Clear Filters &amp; Show All</Button>}
            />
          ) : (
            <>
              <div className="grid grid-cols-2 gap-2.5 sm:gap-5 md:grid-cols-3 xl:grid-cols-4">
                {data.items.map((product) => (
                  <ProductCard key={product.id} product={product} />
                ))}
              </div>
              <Pagination
                page={data.page}
                totalPages={data.totalPages}
                onPageChange={(nextPage) => updateFilter({ page: String(nextPage) })}
              />
            </>
          )}
        </div>
      </div>

      {/* Mobile Filter Drawer / Bottom Sheet */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div className="fixed inset-0 bg-black/50" onClick={() => setDrawerOpen(false)} />
          <div className="relative z-10 ml-auto flex h-full w-80 max-w-[85vw] flex-col bg-white p-5 shadow-2xl">
            <div className="flex items-center justify-between border-b border-surface-border pb-3">
              <span className="font-serif text-lg font-bold">Filter Products</span>
              <button
                type="button"
                onClick={() => setDrawerOpen(false)}
                className="rounded-lg p-1.5 hover:bg-surface-muted"
                aria-label="Close filters"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="mt-4 flex-1 overflow-y-auto">{FilterControls}</div>
            <div className="border-t border-surface-border pt-3">
              <Button className="w-full" onClick={() => setDrawerOpen(false)}>
                View Results
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
