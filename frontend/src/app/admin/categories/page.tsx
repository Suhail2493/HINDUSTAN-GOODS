"use client";

import React, { useEffect, useState } from "react";
import { ImagePlus, Trash2 } from "lucide-react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import type { CategoryDto } from "@/types";
import { Badge, Button } from "@/components/common/ui";

export default function AdminCategoriesPage() {
  const { notify } = useToast();
  const [categories, setCategories] = useState<CategoryDto[]>([]);
  const [name, setName] = useState("");
  const [parentId, setParentId] = useState("");
  const [description, setDescription] = useState("");
  const [isFeatured, setIsFeatured] = useState(true);
  const [saving, setSaving] = useState(false);

  const load = () => {
    adminService.listCategories().then(setCategories).catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, []);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await adminService.createCategory({
        name,
        parentId: parentId ? Number(parentId) : null,
        description,
        isFeatured,
      });
      setName("");
      setParentId("");
      setDescription("");
      notify("Category created");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    } finally {
      setSaving(false);
    }
  };

  const handleUploadImg = async (id: number, file: File) => {
    try {
      await adminService.uploadCategoryImage(id, file);
      notify("Category image uploaded to GCS");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleDelete = async (id: number) => {
    try {
      await adminService.deleteCategory(id);
      notify("Category deleted", "info");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">Category Management</h1>

      <form onSubmit={handleCreate} className="grid gap-3 rounded-2xl border border-surface-border bg-white p-5 sm:grid-cols-2">
        <div>
          <label className="text-xs font-medium text-ink-muted">Category Name</label>
          <input required value={name} onChange={(e) => setName(e.target.value)} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
        </div>
        <div>
          <label className="text-xs font-medium text-ink-muted">Parent Category (optional)</label>
          <select value={parentId} onChange={(e) => setParentId(e.target.value)} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm">
            <option value="">Top-level Category</option>
            {categories.map((c) => (
              <option key={c.id} value={c.id}>{c.name}</option>
            ))}
          </select>
        </div>
        <div className="sm:col-span-2">
          <label className="text-xs font-medium text-ink-muted">Description</label>
          <input value={description} onChange={(e) => setDescription(e.target.value)} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
        </div>
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={isFeatured} onChange={(e) => setIsFeatured(e.target.checked)} /> Show in Featured Categories
        </label>
        <div className="sm:col-span-2">
          <Button type="submit" loading={saving}>Create Category</Button>
        </div>
      </form>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {categories.map((c) => (
          <div key={c.id} className="flex flex-col justify-between rounded-2xl border border-surface-border bg-white p-4">
            <div className="flex items-start gap-3">
              {c.imageUrl ? (
                <img src={c.imageUrl} alt={c.name} className="h-14 w-14 rounded-xl border border-surface-border bg-white object-contain" />
              ) : (
                <div className="flex h-14 w-14 items-center justify-center rounded-xl bg-brand-50 font-serif text-lg font-bold text-brand-900">
                  {c.name.charAt(0)}
                </div>
              )}
              <div className="min-w-0 flex-1">
                <p className="truncate font-semibold text-ink">{c.name}</p>
                <p className="text-xs text-ink-subtle">/{c.slug}</p>
                {c.parentName && <p className="text-xs text-brand-700">Parent: {c.parentName}</p>}
              </div>
              {c.isFeatured && <Badge tone="brand">Featured</Badge>}
            </div>

            <div className="mt-4 flex items-center justify-between border-t border-surface-border pt-3 text-xs">
              <label className="inline-flex cursor-pointer items-center gap-1.5 font-medium text-ink hover:underline">
                <ImagePlus className="h-3.5 w-3.5" /> Upload Image
                <input
                  type="file"
                  accept="image/*"
                  className="hidden"
                  onChange={(e) => {
                    const f = e.target.files?.[0];
                    if (f) handleUploadImg(c.id, f);
                  }}
                />
              </label>
              <button
                type="button"
                onClick={() => handleDelete(c.id)}
                className="inline-flex items-center gap-1 text-rose-600 hover:underline"
              >
                <Trash2 className="h-3.5 w-3.5" /> Delete
              </button>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
