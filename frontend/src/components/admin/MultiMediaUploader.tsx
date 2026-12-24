"use client";

import React, { useRef, useState } from "react";
import {
  ArrowDown,
  ArrowUp,
  CheckCircle2,
  Crop,
  Film,
  ImagePlus,
  RefreshCw,
  RotateCw,
  Star,
  Trash2,
  Upload,
  X,
} from "lucide-react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { formatBytes } from "@/lib/format";
import type { ProductMediaDto, ProductVariantDto } from "@/types";
import { Badge, Button } from "@/components/common/ui";
import { ImageCropResizeEditor } from "@/components/admin/ImageCropResizeEditor";

const ALLOWED_EXTENSIONS = ["jpg", "jpeg", "png", "webp", "avif", "mp4", "webm"];
const MAX_IMAGE_BYTES = 10 * 1024 * 1024;
const MAX_VIDEO_BYTES = 100 * 1024 * 1024;

interface UploadQueueItem {
  localId: string;
  file: File;
  previewUrl: string;
  isVideo: boolean;
  progress: number;
  status: "queued" | "uploading" | "done" | "error" | "cancelled";
  error?: string;
  controller?: AbortController;
}

export function MultiMediaUploader({
  productId,
  variants,
  media,
  onMediaChange,
}: {
  productId: number;
  variants: ProductVariantDto[];
  media: ProductMediaDto[];
  onMediaChange: (next: ProductMediaDto[]) => void;
}) {
  const { notify } = useToast();
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const replaceInputRef = useRef<HTMLInputElement | null>(null);

  const [dragOver, setDragOver] = useState(false);
  const [queue, setQueue] = useState<UploadQueueItem[]>([]);
  const [selectedVariantId, setSelectedVariantId] = useState<string>("");
  const [draggedMediaId, setDraggedMediaId] = useState<number | null>(null);
  const [replaceTargetId, setReplaceTargetId] = useState<number | null>(null);
  const [cropTarget, setCropTarget] = useState<{ media: ProductMediaDto; file: File } | null>(null);
  const [loadingCropId, setLoadingCropId] = useState<number | null>(null);
  const [savingCrop, setSavingCrop] = useState(false);

  const validateFile = (file: File): string | null => {
    const ext = file.name.split(".").pop()?.toLowerCase() || "";
    if (!ALLOWED_EXTENSIONS.includes(ext)) {
      return `Unsupported extension .${ext}. Allowed: JPG, JPEG, PNG, WebP, AVIF, MP4, WebM.`;
    }
    const isVideo = ext === "mp4" || ext === "webm";
    const max = isVideo ? MAX_VIDEO_BYTES : MAX_IMAGE_BYTES;
    if (file.size > max) {
      return `Exceeds max ${isVideo ? "100 MB video" : "10 MB image"} limit.`;
    }
    return null;
  };

  const startSingleUpload = async (item: UploadQueueItem) => {
    const controller = new AbortController();
    setQueue((prev) =>
      prev.map((q) =>
        q.localId === item.localId ? { ...q, status: "uploading", progress: 0, error: undefined, controller } : q
      )
    );

    try {
      const uploaded = await adminService.uploadSingleMedia(productId, item.file, {
        variantId: selectedVariantId ? Number(selectedVariantId) : null,
        signal: controller.signal,
        onProgress: (pct) => {
          setQueue((prev) =>
            prev.map((q) => (q.localId === item.localId ? { ...q, progress: pct } : q))
          );
        },
      });
      setQueue((prev) =>
        prev.map((q) => (q.localId === item.localId ? { ...q, status: "done", progress: 100 } : q))
      );
      onMediaChange([...mediaRef.current, uploaded]);
    } catch (err) {
      const cancelled = controller.signal.aborted;
      setQueue((prev) =>
        prev.map((q) =>
          q.localId === item.localId
            ? {
                ...q,
                status: cancelled ? "cancelled" : "error",
                error: cancelled ? "Cancelled" : extractErrorMessage(err, "Upload failed"),
              }
            : q
        )
      );
    }
  };

  // Keep latest media ref for concurrent uploads
  const mediaRef = useRef(media);
  mediaRef.current = media;

  const enqueueFiles = (fileList: FileList | File[]) => {
    const files = Array.from(fileList);
    if (!files.length) return;

    const newItems: UploadQueueItem[] = files.map((file) => {
      const err = validateFile(file);
      const ext = file.name.split(".").pop()?.toLowerCase() || "";
      return {
        localId: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
        file,
        previewUrl: URL.createObjectURL(file),
        isVideo: ext === "mp4" || ext === "webm",
        progress: 0,
        status: err ? "error" : "queued",
        error: err || undefined,
      };
    });

    setQueue((prev) => [...prev, ...newItems]);
    newItems.filter((i) => i.status === "queued").forEach((item) => startSingleUpload(item));
  };

  const cancelUpload = (localId: string) => {
    const found = queue.find((q) => q.localId === localId);
    found?.controller?.abort();
  };

  const overallProgress = queue.length
    ? Math.round(queue.reduce((sum, q) => sum + q.progress, 0) / queue.length)
    : 0;

  const handleSetPrimary = async (mediaId: number) => {
    try {
      await adminService.setPrimaryMedia(productId, mediaId);
      onMediaChange(media.map((m) => ({ ...m, isPrimary: m.id === mediaId })));
      notify("Primary product image updated");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleDelete = async (mediaId: number) => {
    try {
      await adminService.deleteMedia(productId, mediaId);
      const remaining = media.filter((m) => m.id !== mediaId);
      if (remaining.length > 0 && !remaining.some((m) => m.isPrimary)) {
        const firstImg = remaining.find((m) => m.mediaType === "IMAGE");
        if (firstImg) firstImg.isPrimary = true;
      }
      onMediaChange(remaining);
      notify("Media deleted", "info");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const persistOrder = async (nextList: ProductMediaDto[]) => {
    onMediaChange(nextList.map((m, i) => ({ ...m, displayOrder: i })));
    try {
      const saved = await adminService.reorderMedia(
        productId,
        nextList.map((m) => m.id)
      );
      onMediaChange(saved);
      notify("Gallery order saved");
    } catch (err) {
      notify(extractErrorMessage(err, "Failed saving gallery order"), "error");
    }
  };

  const moveIndex = (fromIdx: number, toIdx: number) => {
    if (toIdx < 0 || toIdx >= media.length || fromIdx === toIdx) return;
    const copy = [...media];
    const [moved] = copy.splice(fromIdx, 1);
    copy.splice(toIdx, 0, moved);
    persistOrder(copy);
  };

  const handleDropReorder = (targetId: number) => {
    if (draggedMediaId === null || draggedMediaId === targetId) return;
    const fromIdx = media.findIndex((m) => m.id === draggedMediaId);
    const toIdx = media.findIndex((m) => m.id === targetId);
    setDraggedMediaId(null);
    moveIndex(fromIdx, toIdx);
  };

  const handleReplaceFile = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file || replaceTargetId === null) return;
    try {
      const updated = await adminService.replaceMedia(productId, replaceTargetId, file);
      onMediaChange(media.map((m) => (m.id === updated.id ? updated : m)));
      notify("Media replaced");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    } finally {
      setReplaceTargetId(null);
    }
  };

  const handleVariantLink = async (mediaId: number, val: string) => {
    try {
      const updated = await adminService.linkMediaVariant(productId, mediaId, val ? Number(val) : null);
      onMediaChange(media.map((m) => (m.id === updated.id ? updated : m)));
      notify("Variant link updated");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleOpenCropEditor = async (item: ProductMediaDto) => {
    setLoadingCropId(item.id);
    try {
      const res = await fetch(item.publicUrl, { mode: "cors" });
      if (!res.ok) {
        throw new Error(`HTTP ${res.status}`);
      }
      const blob = await res.blob();
      const file = new File([blob], item.originalFilename || `product-${item.id}.jpg`, {
        type: blob.type || item.mimeType || "image/jpeg",
      });
      setCropTarget({ media: item, file });
    } catch {
      notify("Could not load image for cropping. Try Replace to upload a cropped copy.", "error");
    } finally {
      setLoadingCropId(null);
    }
  };

  const handleApplyCrop = async (editedFile: File) => {
    if (!cropTarget) return;
    setSavingCrop(true);
    try {
      const updated = await adminService.replaceMedia(productId, cropTarget.media.id, editedFile);
      onMediaChange(media.map((m) => (m.id === updated.id ? updated : m)));
      setCropTarget(null);
      notify("Image cropped & saved");
    } catch (err) {
      notify(extractErrorMessage(err, "Failed saving cropped image"), "error");
    } finally {
      setSavingCrop(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Target Variant & Dropzone */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-base font-semibold text-ink">Product Images &amp; Videos</h3>
          <p className="text-xs text-ink-muted">
            Select or drag-and-drop 10+ images (JPG, PNG, WebP, AVIF) or videos (MP4, WebM).
          </p>
        </div>

        {variants.length > 0 && (
          <select
            value={selectedVariantId}
            onChange={(e) => setSelectedVariantId(e.target.value)}
            className="h-9 rounded-lg border border-surface-border bg-white px-3 text-xs"
            aria-label="Target variant for upload"
          >
            <option value="">Attach to: Main Product Gallery</option>
            {variants.map((v) => (
              <option key={v.id} value={v.id}>
                Variant: {v.variantName} ({v.sku})
              </option>
            ))}
          </select>
        )}
      </div>

      <div
        onDragOver={(e) => {
          e.preventDefault();
          setDragOver(true);
        }}
        onDragLeave={() => setDragOver(false)}
        onDrop={(e) => {
          e.preventDefault();
          setDragOver(false);
          if (e.dataTransfer.files) enqueueFiles(e.dataTransfer.files);
        }}
        className={`flex flex-col items-center justify-center rounded-2xl border-2 border-dashed p-6 text-center transition sm:p-8 ${
          dragOver ? "border-brand-600 bg-brand-50" : "border-surface-border bg-surface-muted/50"
        }`}
      >
        <Upload className="h-8 w-8 text-brand-600" />
        <p className="mt-2 text-sm font-semibold text-ink">
          Drag &amp; drop multiple images or videos here
        </p>
        <p className="mt-1 text-xs text-ink-muted">
          Images up to 10 MB &bull; Videos up to 100 MB &bull; Real-time progress per file
        </p>
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => fileInputRef.current?.click()}
          className="mt-4"
        >
          <ImagePlus className="h-4 w-4" /> Select Multiple Files
        </Button>
        <input
          ref={fileInputRef}
          type="file"
          multiple
          accept=".jpg,.jpeg,.png,.webp,.avif,.mp4,.webm,image/*,video/mp4,video/webm"
          onChange={(e) => {
            if (e.target.files) enqueueFiles(e.target.files);
            e.target.value = "";
          }}
          className="hidden"
        />
        <input
          ref={replaceInputRef}
          type="file"
          accept=".jpg,.jpeg,.png,.webp,.avif,.mp4,.webm"
          onChange={handleReplaceFile}
          className="hidden"
        />
      </div>

      {/* Upload Queue with Individual + Overall Progress */}
      {queue.length > 0 && (
        <div className="space-y-3 rounded-2xl border border-surface-border bg-white p-4">
          <div className="flex items-center justify-between text-xs font-semibold text-ink">
            <span>Upload Queue ({queue.filter((q) => q.status === "done").length}/{queue.length} completed)</span>
            <div className="flex items-center gap-3">
              <span>Overall: {overallProgress}%</span>
              <button
                type="button"
                onClick={() => setQueue((prev) => prev.filter((q) => q.status === "uploading"))}
                className="text-ink-subtle hover:text-ink"
              >
                Clear finished
              </button>
            </div>
          </div>
          <div className="h-2 w-full overflow-hidden rounded-full bg-surface-muted">
            <div className="h-full bg-brand-600 transition-all" style={{ width: `${overallProgress}%` }} />
          </div>

          <div className="max-h-60 space-y-2 overflow-y-auto">
            {queue.map((q) => (
              <div key={q.localId} className="flex items-center gap-3 rounded-xl border border-surface-border p-2.5 text-xs">
                {q.isVideo ? (
                  <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-ink text-white">
                    <Film className="h-4 w-4" />
                  </div>
                ) : (
                  <img src={q.previewUrl} alt="" className="h-10 w-10 shrink-0 rounded-lg border border-surface-border bg-white object-contain" />
                )}

                <div className="min-w-0 flex-1">
                  <p className="truncate font-medium text-ink">
                    {q.file.name} <span className="text-ink-subtle">({formatBytes(q.file.size)})</span>
                  </p>
                  {q.status === "error" || q.status === "cancelled" ? (
                    <p className="text-rose-600">{q.error}</p>
                  ) : (
                    <div className="mt-1 h-1.5 w-full overflow-hidden rounded-full bg-surface-muted">
                      <div
                        className={`h-full ${q.status === "done" ? "bg-emerald-600" : "bg-ink"}`}
                        style={{ width: `${q.progress}%` }}
                      />
                    </div>
                  )}
                </div>

                <div className="flex shrink-0 items-center gap-1.5">
                  {q.status === "uploading" && (
                    <button
                      type="button"
                      onClick={() => cancelUpload(q.localId)}
                      className="rounded-lg p-1.5 text-rose-600 hover:bg-rose-50"
                      aria-label="Cancel upload"
                    >
                      <X className="h-4 w-4" />
                    </button>
                  )}
                  {(q.status === "error" || q.status === "cancelled") && (
                    <button
                      type="button"
                      onClick={() => startSingleUpload(q)}
                      className="inline-flex items-center gap-1 rounded-lg border border-surface-border px-2 py-1 text-ink hover:bg-surface-muted"
                    >
                      <RotateCw className="h-3 w-3" /> Retry
                    </button>
                  )}
                  {q.status === "done" && <CheckCircle2 className="h-4 w-4 text-emerald-600" />}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Gallery Grid (Drag-and-drop & Touch Reorder, Set Primary, Replace, Delete) */}
      {media.length > 0 && (
        <div>
          <p className="mb-3 text-xs font-semibold uppercase tracking-wider text-ink-subtle">
            Saved Gallery ({media.length} items) &mdash; Drag cards or use arrows to reorder
          </p>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 sm:gap-4 md:grid-cols-3 lg:grid-cols-4">
            {media.map((m, idx) => (
              <div
                key={m.id}
                draggable
                onDragStart={() => setDraggedMediaId(m.id)}
                onDragOver={(e) => e.preventDefault()}
                onDrop={() => handleDropReorder(m.id)}
                className={`flex flex-col overflow-hidden rounded-2xl border bg-white p-2.5 transition ${
                  m.isPrimary ? "border-brand-500 ring-1 ring-brand-500" : "border-surface-border"
                }`}
              >
                <div className="relative aspect-square overflow-hidden rounded-xl border border-surface-border bg-white">
                  {m.mediaType === "VIDEO" ? (
                    <video src={m.publicUrl} controls className="h-full w-full bg-black object-contain" />
                  ) : (
                    <img
                      src={m.thumbnailUrl || m.publicUrl}
                      alt={m.altText || m.originalFilename}
                      className="h-full w-full bg-white object-contain"
                    />
                  )}
                  <div className="absolute left-2 top-2 flex gap-1">
                    {m.isPrimary && <Badge tone="brand">Primary</Badge>}
                    {m.mediaType === "VIDEO" && <Badge tone="neutral">Video</Badge>}
                  </div>
                </div>

                <p className="mt-2 truncate text-xs font-medium text-ink">{m.originalFilename}</p>
                <p className="text-[11px] text-ink-subtle">
                  {formatBytes(m.fileSize)}
                  {m.width && m.height ? ` • ${m.width}x${m.height}` : ""}
                </p>

                {variants.length > 0 && (
                  <select
                    value={m.variantId || ""}
                    onChange={(e) => handleVariantLink(m.id, e.target.value)}
                    className="mt-2 h-8 w-full rounded-lg border border-surface-border px-2 text-[11px]"
                    aria-label="Assign variant"
                  >
                    <option value="">All / Main</option>
                    {variants.map((v) => (
                      <option key={v.id} value={v.id}>
                        {v.variantName}
                      </option>
                    ))}
                  </select>
                )}

                <div className="mt-2.5 flex flex-wrap items-center justify-between gap-1 border-t border-surface-border pt-2">
                  <div className="flex gap-1">
                    <button
                      type="button"
                      disabled={idx === 0}
                      onClick={() => moveIndex(idx, idx - 1)}
                      className="rounded p-1.5 text-ink hover:bg-surface-muted disabled:opacity-30"
                      aria-label="Move earlier"
                    >
                      <ArrowUp className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      disabled={idx === media.length - 1}
                      onClick={() => moveIndex(idx, idx + 1)}
                      className="rounded p-1.5 text-ink hover:bg-surface-muted disabled:opacity-30"
                      aria-label="Move later"
                    >
                      <ArrowDown className="h-3.5 w-3.5" />
                    </button>
                  </div>

                  <div className="flex gap-1">
                    {m.mediaType === "IMAGE" && !m.isPrimary && (
                      <button
                        type="button"
                        onClick={() => handleSetPrimary(m.id)}
                        title="Set as primary image"
                        className="rounded p-1.5 text-brand-700 hover:bg-brand-50"
                        aria-label="Set as primary"
                      >
                        <Star className="h-3.5 w-3.5" />
                      </button>
                    )}
                    {m.mediaType === "IMAGE" && (
                      <button
                        type="button"
                        disabled={loadingCropId === m.id}
                        onClick={() => handleOpenCropEditor(m)}
                        title="Crop & adjust image"
                        className="rounded p-1.5 text-ink hover:bg-surface-muted disabled:opacity-40"
                        aria-label="Crop & adjust image"
                      >
                        <Crop className="h-3.5 w-3.5" />
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        setReplaceTargetId(m.id);
                        replaceInputRef.current?.click();
                      }}
                      title="Replace media"
                      className="rounded p-1.5 text-ink hover:bg-surface-muted"
                      aria-label="Replace media"
                    >
                      <RefreshCw className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => handleDelete(m.id)}
                      title="Delete media"
                      className="rounded p-1.5 text-rose-600 hover:bg-rose-50"
                      aria-label="Delete media"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {cropTarget && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-2 sm:p-4"
          role="dialog"
          aria-modal="true"
          aria-label="Crop and adjust product image"
        >
          <div className="max-h-[92vh] w-full max-w-4xl overflow-y-auto rounded-2xl bg-white p-3 shadow-2xl sm:p-5">
            <div className="mb-3 flex items-center justify-between gap-2">
              <div className="min-w-0">
                <h4 className="font-serif text-lg font-bold text-ink">Crop &amp; Adjust Image</h4>
                <p className="truncate text-xs text-ink-muted">
                  {cropTarget.media.originalFilename}
                  {savingCrop ? " — Uploading updated image..." : ""}
                </p>
              </div>
              <button
                type="button"
                disabled={savingCrop}
                onClick={() => setCropTarget(null)}
                className="rounded-lg p-1.5 text-ink-muted hover:bg-surface-muted hover:text-ink disabled:opacity-40"
                aria-label="Close crop editor"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <ImageCropResizeEditor
              file={cropTarget.file}
              defaultPreset="square"
              onApply={handleApplyCrop}
              onCancel={() => {
                if (!savingCrop) setCropTarget(null);
              }}
            />
          </div>
        </div>
      )}
    </div>
  );
}
