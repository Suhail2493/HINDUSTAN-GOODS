"use client";

import React, { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Edit3, Eye, EyeOff, Plus, Search, Trash2, X } from "lucide-react";
import { adminProductSchema } from "@/schemas";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { formatCurrency } from "@/lib/format";
import type { CategoryDto, PagedResponse, ProductDetailDto, ProductSummaryDto } from "@/types";
import { Badge, Button, ConfirmDialog, Pagination } from "@/components/common/ui";
import { MultiMediaUploader } from "@/components/admin/MultiMediaUploader";

export default function AdminProductsPage() {
  const { notify } = useToast();
  const [products, setProducts] = useState<PagedResponse<ProductSummaryDto> | null>(null);
  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);

  const [editorOpen, setEditorOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState<ProductDetailDto | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<ProductSummaryDto | null>(null);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(adminProductSchema),
    defaultValues: {
      categoryId: 0,
      name: "",
      slug: "",
      sku: "",
      brand: "",
      shortDescription: "",
      description: "",
      specificationsJson: "",
      regularPrice: 999,
      discountedPrice: undefined,
      taxRate: 18,
      initialStock: 10,
      lowStockThreshold: 5,
      isFeatured: false,
      isBestseller: false,
      isTrending: false,
      isNewArrival: true,
      published: true,
      metaTitle: "",
      metaDescription: "",
    },
  });

  const loadProducts = () => {
    adminService
      .listProducts({ q: search || undefined, page, size: 15 })
      .then(setProducts)
      .catch(() => undefined);
  };

  useEffect(() => {
    adminService.listCategories().then(setCategories).catch(() => undefined);
  }, []);

  useEffect(() => {
    loadProducts();
  }, [page, search]);

  const openCreate = () => {
    setEditingProduct(null);
    reset({
      categoryId: categories[0]?.id || 0,
      name: "",
      slug: "",
      sku: "",
      brand: "",
      shortDescription: "",
      description: "",
      specificationsJson: "",
      regularPrice: 999,
      discountedPrice: undefined,
      taxRate: 18,
      initialStock: 10,
      lowStockThreshold: 5,
      isFeatured: false,
      isBestseller: false,
      isTrending: false,
      isNewArrival: true,
      published: true,
      metaTitle: "",
      metaDescription: "",
    });
    setEditorOpen(true);
  };

  const openEdit = async (id: number) => {
    try {
      const detail = await adminService.getProduct(id);
      setEditingProduct(detail);
      reset({
        categoryId: detail.categoryId,
        name: detail.name,
        slug: detail.slug,
        sku: detail.sku,
        brand: detail.brand || "",
        shortDescription: detail.shortDescription || "",
        description: detail.description || "",
        specificationsJson: detail.specificationsJson || "",
        regularPrice: detail.regularPrice,
        discountedPrice: detail.discountedPrice ?? undefined,
        taxRate: detail.taxRate,
        initialStock: detail.stockQuantity,
        lowStockThreshold: 5,
        isFeatured: detail.isFeatured,
        isBestseller: detail.isBestseller,
        isTrending: detail.isTrending,
        isNewArrival: detail.isNewArrival,
        published: detail.published,
        metaTitle: detail.metaTitle || "",
        metaDescription: detail.metaDescription || "",
      });
      setEditorOpen(true);
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const onSaveProduct = handleSubmit(async (values) => {
    try {
      let saved: ProductDetailDto;
      if (editingProduct) {
        saved = await adminService.updateProduct(editingProduct.id, values);
        notify("Product updated");
      } else {
        saved = await adminService.createProduct(values);
        notify("Product created! You can now upload multiple images & videos below.");
      }
      setEditingProduct(saved);
      loadProducts();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  });

  const handleTogglePublish = async (p: ProductSummaryDto) => {
    try {
      await adminService.togglePublish(p.id, !p.published);
      notify(p.published ? "Product unpublished" : "Product published");
      loadProducts();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    try {
      await adminService.deleteProduct(deleteTarget.id, false);
      notify("Product archived", "info");
      setDeleteTarget(null);
      loadProducts();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="font-serif text-2xl font-bold text-ink">Products &amp; Multi-Media</h1>
          <p className="text-xs text-ink-muted">Manage catalog SKUs, pricing, SEO metadata, and GCS media galleries.</p>
        </div>
        <Button onClick={openCreate}>
          <Plus className="h-4 w-4" /> Add Product
        </Button>
      </div>

      {/* Search Bar */}
      <div className="relative max-w-md">
        <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-subtle" />
        <input
          type="search"
          value={search}
          onChange={(e) => {
            setPage(0);
            setSearch(e.target.value);
          }}
          placeholder="Search products by name, SKU, or brand..."
          className="h-10 w-full rounded-xl border border-surface-border bg-white pl-9 pr-3 text-sm"
        />
      </div>

      {/* Product Editor Drawer/Modal */}
      {editorOpen && (
        <div className="rounded-2xl border border-surface-border bg-white p-5 shadow-card sm:p-6">
          <div className="flex items-center justify-between border-b border-surface-border pb-4">
            <h2 className="font-serif text-xl font-bold text-ink">
              {editingProduct ? `Edit: ${editingProduct.name}` : "Create New Product"}
            </h2>
            <button
              type="button"
              onClick={() => setEditorOpen(false)}
              className="rounded-lg p-1.5 hover:bg-surface-muted"
              aria-label="Close product editor"
            >
              <X className="h-5 w-5" />
            </button>
          </div>

          <form onSubmit={onSaveProduct} className="mt-5 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <div>
              <label className="text-xs font-medium text-ink-muted">Category</label>
              <select {...register("categoryId")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm">
                <option value={0}>Select Category</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.parentName ? `${c.parentName} › ` : ""}{c.name}
                  </option>
                ))}
              </select>
              {errors.categoryId && <p className="mt-1 text-xs text-rose-600">{errors.categoryId.message}</p>}
            </div>

            <div>
              <label className="text-xs font-medium text-ink-muted">Product Name</label>
              <input {...register("name")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
              {errors.name && <p className="mt-1 text-xs text-rose-600">{errors.name.message}</p>}
            </div>

            <div>
              <label className="text-xs font-medium text-ink-muted">Unique SKU</label>
              <input {...register("sku")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm uppercase" />
              {errors.sku && <p className="mt-1 text-xs text-rose-600">{errors.sku.message}</p>}
            </div>

            <div>
              <label className="text-xs font-medium text-ink-muted">Brand</label>
              <input {...register("brand")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
            </div>

            <div>
              <label className="text-xs font-medium text-ink-muted">Regular Price (₹)</label>
              <input type="number" step="0.01" {...register("regularPrice")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
              {errors.regularPrice && <p className="mt-1 text-xs text-rose-600">{errors.regularPrice.message}</p>}
            </div>

            <div>
              <label className="text-xs font-medium text-ink-muted">Discounted Price (₹, optional)</label>
              <input type="number" step="0.01" {...register("discountedPrice")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
              {errors.discountedPrice && <p className="mt-1 text-xs text-rose-600">{errors.discountedPrice.message}</p>}
            </div>

            {!editingProduct && (
              <div>
                <label className="text-xs font-medium text-ink-muted">Initial Stock</label>
                <input type="number" {...register("initialStock")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                {errors.initialStock && <p className="mt-1 text-xs text-rose-600">{errors.initialStock.message}</p>}
              </div>
            )}

            <div>
              <label className="text-xs font-medium text-ink-muted">SEO Slug (optional)</label>
              <input {...register("slug")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
            </div>

            <div>
              <label className="text-xs font-medium text-ink-muted">SEO Title</label>
              <input {...register("metaTitle")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
            </div>

            <div className="sm:col-span-2 lg:col-span-3">
              <label className="text-xs font-medium text-ink-muted">Short Description</label>
              <input {...register("shortDescription")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
            </div>

            <div className="sm:col-span-2 lg:col-span-3">
              <label className="text-xs font-medium text-ink-muted">Full Description</label>
              <textarea rows={3} {...register("description")} className="mt-1 w-full rounded-lg border border-surface-border p-3 text-sm" />
            </div>

            <div className="sm:col-span-2 lg:col-span-3 flex flex-wrap gap-4 text-sm">
              <label className="flex items-center gap-2"><input type="checkbox" {...register("published")} /> Published</label>
              <label className="flex items-center gap-2"><input type="checkbox" {...register("isFeatured")} /> Featured</label>
              <label className="flex items-center gap-2"><input type="checkbox" {...register("isBestseller")} /> Bestseller</label>
              <label className="flex items-center gap-2"><input type="checkbox" {...register("isTrending")} /> Trending</label>
              <label className="flex items-center gap-2"><input type="checkbox" {...register("isNewArrival")} /> New Arrival</label>
            </div>

            <div className="sm:col-span-2 lg:col-span-3">
              <Button type="submit" loading={isSubmitting}>
                {editingProduct ? "Update Product Details" : "Save Product & Enable Media Upload"}
              </Button>
            </div>
          </form>

          {editingProduct && (
            <div className="mt-8 border-t border-surface-border pt-6">
              <MultiMediaUploader
                productId={editingProduct.id}
                variants={editingProduct.variants}
                media={editingProduct.media}
                onMediaChange={(nextMedia) => {
                  setEditingProduct({ ...editingProduct, media: nextMedia });
                  loadProducts();
                }}
              />
            </div>
          )}
        </div>
      )}

      {/* Responsive Product List (Mobile Cards + Desktop Table) */}
      <div className="space-y-3 md:hidden">
        {products?.items.map((p) => (
          <div key={p.id} className="rounded-2xl border border-surface-border bg-white p-4">
            <div className="flex items-start gap-3">
              {p.primaryThumbnailUrl ? (
                <img src={p.primaryThumbnailUrl} alt={p.name} className="h-14 w-14 rounded-xl border border-surface-border bg-white object-contain" />
              ) : (
                <div className="flex h-14 w-14 items-center justify-center rounded-xl bg-surface-muted text-xs text-ink-subtle">No Img</div>
              )}
              <div className="min-w-0 flex-1">
                <p className="truncate font-semibold text-ink">{p.name}</p>
                <p className="text-xs text-ink-subtle">{p.sku} &bull; {p.categoryName}</p>
                <div className="mt-1 flex items-center gap-2">
                  <span className="text-sm font-bold">{formatCurrency(p.effectivePrice)}</span>
                  <Badge tone={p.published ? "success" : "warning"}>{p.published ? "Published" : "Draft"}</Badge>
                </div>
              </div>
            </div>
            <div className="mt-3 flex justify-end gap-2 border-t border-surface-border pt-2.5">
              <Button size="sm" variant="outline" onClick={() => openEdit(p.id)}>Edit &amp; Media</Button>
              <Button size="sm" variant="ghost" onClick={() => handleTogglePublish(p)}>
                {p.published ? "Unpublish" : "Publish"}
              </Button>
              <Button size="sm" variant="ghost" onClick={() => setDeleteTarget(p)} className="text-rose-600">
                Archive
              </Button>
            </div>
          </div>
        ))}
      </div>

      <div className="hidden overflow-x-auto rounded-2xl border border-surface-border bg-white md:block">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-surface-border bg-surface-muted text-xs uppercase text-ink-subtle">
            <tr>
              <th className="px-4 py-3">Product</th>
              <th className="px-4 py-3">SKU</th>
              <th className="px-4 py-3">Price</th>
              <th className="px-4 py-3">Stock</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-surface-border">
            {products?.items.map((p) => (
              <tr key={p.id} className="hover:bg-surface-muted/40">
                <td className="px-4 py-3">
                  <div className="flex items-center gap-3">
                    {p.primaryThumbnailUrl ? (
                      <img src={p.primaryThumbnailUrl} alt="" className="h-10 w-10 rounded-lg border border-surface-border bg-white object-contain" />
                    ) : (
                      <div className="h-10 w-10 rounded-lg bg-surface-muted" />
                    )}
                    <div>
                      <p className="font-semibold text-ink">{p.name}</p>
                      <p className="text-xs text-ink-subtle">{p.categoryName}</p>
                    </div>
                  </div>
                </td>
                <td className="px-4 py-3 text-xs font-mono">{p.sku}</td>
                <td className="px-4 py-3 font-medium">{formatCurrency(p.effectivePrice)}</td>
                <td className="px-4 py-3">{p.stockQuantity}</td>
                <td className="px-4 py-3">
                  <Badge tone={p.published ? "success" : "warning"}>{p.published ? "Published" : "Draft"}</Badge>
                </td>
                <td className="px-4 py-3 text-right">
                  <div className="inline-flex gap-1">
                    <button
                      type="button"
                      onClick={() => openEdit(p.id)}
                      className="rounded-lg p-2 text-ink hover:bg-surface-muted"
                      title="Edit & Upload Media"
                    >
                      <Edit3 className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => handleTogglePublish(p)}
                      className="rounded-lg p-2 text-ink hover:bg-surface-muted"
                      title={p.published ? "Unpublish" : "Publish"}
                    >
                      {p.published ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                    </button>
                    <button
                      type="button"
                      onClick={() => setDeleteTarget(p)}
                      className="rounded-lg p-2 text-rose-600 hover:bg-rose-50"
                      title="Archive product"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {products && <Pagination page={products.page} totalPages={products.totalPages} onPageChange={setPage} />}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Archive Product?"
        message={`"${deleteTarget?.name}" will be hidden from the storefront while keeping order history intact.`}
        confirmLabel="Archive Product"
        danger
        onConfirm={handleDelete}
        onClose={() => setDeleteTarget(null)}
      />
    </div>
  );
}
