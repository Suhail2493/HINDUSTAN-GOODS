"use client";

import React, { useEffect, useRef, useState } from "react";
import { ArrowDown, ArrowUp, Crop, Film, Trash2, X } from "lucide-react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { formatBytes, isVideoUrl } from "@/lib/format";
import type { BannerDto } from "@/types";
import { Badge, Button } from "@/components/common/ui";
import {
  ImageCropResizeEditor,
  type ImageCropResizeEditorHandle,
} from "@/components/admin/ImageCropResizeEditor";

interface QueuedMediaItem {
  id: string;
  sourceFile: File;
  uploadFile: File;
  previewUrl: string;
  isVideo: boolean;
  edited: boolean;
}

export default function AdminHomepagePage() {
  const { notify } = useToast();
  const [banners, setBanners] = useState<BannerDto[]>([]);
  const [sections, setSections] = useState<
    Array<{
      id: number;
      sectionKey: string;
      title: string;
      subtitle?: string;
      displayOrder: number;
      maxItems: number;
      active: boolean;
    }>
  >([]);

  const [title, setTitle] = useState("");
  const [subtitle, setSubtitle] = useState("");
  const [placement, setPlacement] = useState("HERO");
  const [ctaUrl, setCtaUrl] = useState("/products");
  const [queuedItems, setQueuedItems] = useState<QueuedMediaItem[]>([]);
  const [activeCropId, setActiveCropId] = useState<string | null>(null);
  const [fileInputKey, setFileInputKey] = useState(0);
  const [creating, setCreating] = useState(false);
  const [uploadStatus, setUploadStatus] = useState<string | null>(null);
  const [uploadError, setUploadError] = useState<string | null>(null);
  const cropperRef = useRef<ImageCropResizeEditorHandle | null>(null);

  const load = () => {
    adminService.listBanners().then(setBanners).catch(() => undefined);
    adminService.listSections().then(setSections).catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, []);

  const clearQueue = (items: QueuedMediaItem[]) => {
    items.forEach((item) => URL.revokeObjectURL(item.previewUrl));
  };

  const handleFilesSelected = (fileList: FileList | null) => {
    setUploadError(null);
    if (!fileList || fileList.length === 0) return;

    const incoming: QueuedMediaItem[] = Array.from(fileList).map((file, idx) => {
      const lower = file.name.toLowerCase();
      const isVideo =
        file.type.startsWith("video/") || lower.endsWith(".mp4") || lower.endsWith(".webm");
      return {
        id: `${Date.now()}-${idx}-${Math.random().toString(36).slice(2, 7)}`,
        sourceFile: file,
        uploadFile: file,
        previewUrl: URL.createObjectURL(file),
        isVideo,
        edited: false,
      };
    });

    setQueuedItems((prev) => {
      const next = [...prev, ...incoming];
      if (next.length === 1 && !next[0].isVideo) {
        setActiveCropId(next[0].id);
      } else if (incoming.length > 0 && !incoming[0].isVideo && !activeCropId) {
        setActiveCropId(null);
      }
      return next;
    });
    setFileInputKey((k) => k + 1);
  };

  const moveItem = (index: number, delta: number) => {
    const target = index + delta;
    if (target < 0 || target >= queuedItems.length) return;
    setQueuedItems((prev) => {
      const copy = [...prev];
      const [item] = copy.splice(index, 1);
      copy.splice(target, 0, item);
      return copy;
    });
  };

  const removeItem = (id: string) => {
    setQueuedItems((prev) => {
      const found = prev.find((i) => i.id === id);
      if (found) URL.revokeObjectURL(found.previewUrl);
      return prev.filter((i) => i.id !== id);
    });
    if (activeCropId === id) {
      setActiveCropId(null);
    }
  };

  const applyEditedFileToItem = (id: string, editedFile: File) => {
    setQueuedItems((prev) =>
      prev.map((item) => {
        if (item.id !== id) return item;
        URL.revokeObjectURL(item.previewUrl);
        return {
          ...item,
          uploadFile: editedFile,
          previewUrl: URL.createObjectURL(editedFile),
          edited: true,
        };
      })
    );
  };

  const activeCropItem = queuedItems.find((i) => i.id === activeCropId && !i.isVideo) || null;

  const handleCreateBanner = async (e: React.FormEvent) => {
    e.preventDefault();
    setUploadError(null);
    if (queuedItems.length === 0) {
      const msg = "Please select at least one image or video to upload";
      setUploadError(msg);
      notify(msg, "error");
      return;
    }

    setCreating(true);
    try {
      let itemsToUpload = [...queuedItems];

      // Auto-apply active crop/resize if open
      if (activeCropItem && cropperRef.current) {
        const edited = await cropperRef.current.applyChanges();
        if (edited) {
          applyEditedFileToItem(activeCropItem.id, edited);
          itemsToUpload = itemsToUpload.map((it) =>
            it.id === activeCropItem.id ? { ...it, uploadFile: edited, edited: true } : it
          );
        }
      }

      const baseOrder = banners.filter((b) => b.placement === placement).length;

      for (let i = 0; i < itemsToUpload.length; i++) {
        setUploadStatus(`Uploading ${i + 1} of ${itemsToUpload.length}...`);
        const slideTitle =
          itemsToUpload.length > 1 ? `${title.trim()} (${i + 1})` : title.trim();
        await adminService.createBanner(
          {
            title: slideTitle,
            subtitle,
            placement,
            ctaUrl,
            displayOrder: baseOrder + i,
            active: true,
          },
          itemsToUpload[i].uploadFile
        );
      }

      clearQueue(queuedItems);
      setQueuedItems([]);
      setActiveCropId(null);
      setTitle("");
      setSubtitle("");
      setUploadStatus(null);
      setFileInputKey((k) => k + 1);
      notify(
        itemsToUpload.length > 1
          ? `${itemsToUpload.length} slides uploaded and published!`
          : "Banner uploaded and published"
      );
      load();
    } catch (err) {
      const msg = extractErrorMessage(err, "Unable to upload banner");
      setUploadError(msg);
      notify(msg, "error");
    } finally {
      setUploadStatus(null);
      setCreating(false);
    }
  };

  const handleToggleSection = async (s: (typeof sections)[number]) => {
    try {
      await adminService.updateSection(s.sectionKey, {
        title: s.title,
        subtitle: s.subtitle,
        displayOrder: s.displayOrder,
        maxItems: s.maxItems,
        active: !s.active,
      });
      notify("Homepage section updated");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-8">
      <div>
        <h1 className="font-serif text-2xl font-bold text-ink">
          Homepage Slides, Banners &amp; Video Section
        </h1>
        <p className="mt-1 text-xs text-ink-muted">
          Upload multiple images for the Hero Slide View, Promotional Banners, or MP4/WebM videos for the Homepage Video Showcase.
        </p>
      </div>

      <form
        onSubmit={handleCreateBanner}
        className="grid gap-3 rounded-2xl border border-surface-border bg-white p-5 sm:grid-cols-2"
      >
        <input
          required
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="Banner / Slide Title"
          className="h-10 rounded-lg border border-surface-border px-3 text-sm"
        />
        <input
          value={subtitle}
          onChange={(e) => setSubtitle(e.target.value)}
          placeholder="Subtitle (optional)"
          className="h-10 rounded-lg border border-surface-border px-3 text-sm"
        />
        <select
          value={placement}
          onChange={(e) => setPlacement(e.target.value)}
          className="h-10 rounded-lg border border-surface-border px-3 text-sm"
        >
          <option value="HERO">Hero Banner / Slide View (Top Carousel)</option>
          <option value="PROMO">Promotional Banner (Offer Grid)</option>
          <option value="VIDEO">Video Showcase Section</option>
        </select>
        <input
          value={ctaUrl}
          onChange={(e) => setCtaUrl(e.target.value)}
          placeholder="CTA URL (e.g. /products)"
          className="h-10 rounded-lg border border-surface-border px-3 text-sm"
        />

        <div className="sm:col-span-2">
          <label className="text-xs font-medium text-ink-muted">
            Select Multiple Images or Videos (JPG, PNG, WebP, AVIF, MP4, WebM)
          </label>
          <input
            key={fileInputKey}
            type="file"
            multiple
            accept="image/jpeg,image/png,image/webp,image/avif,video/mp4,video/webm"
            onChange={(e) => handleFilesSelected(e.target.files)}
            className="mt-1.5 block w-full text-xs"
          />

          {queuedItems.length > 0 && (
            <div className="mt-3 space-y-2 rounded-xl border border-surface-border bg-surface-muted p-3">
              <div className="flex items-center justify-between text-xs font-semibold text-ink">
                <span>Selected Slides / Media ({queuedItems.length})</span>
                <button
                  type="button"
                  onClick={() => {
                    clearQueue(queuedItems);
                    setQueuedItems([]);
                    setActiveCropId(null);
                  }}
                  className="text-rose-600 hover:underline"
                >
                  Clear all
                </button>
              </div>

              <div className="grid gap-2 sm:grid-cols-2">
                {queuedItems.map((item, idx) => (
                  <div
                    key={item.id}
                    className={`flex items-center gap-3 rounded-xl border bg-white p-2.5 ${
                      activeCropId === item.id ? "border-brand-500 ring-1 ring-brand-500" : "border-surface-border"
                    }`}
                  >
                    {item.isVideo ? (
                      <div className="flex h-14 w-20 shrink-0 items-center justify-center rounded-lg bg-ink text-white">
                        <Film className="h-5 w-5" />
                      </div>
                    ) : (
                      <img
                        src={item.previewUrl}
                        alt={item.uploadFile.name}
                        className="h-14 w-20 shrink-0 rounded-lg border border-surface-border bg-white object-contain"
                      />
                    )}

                    <div className="min-w-0 flex-1 text-xs">
                      <p className="truncate font-semibold text-ink">
                        #{idx + 1} &bull; {item.uploadFile.name}
                      </p>
                      <p className="text-ink-muted">
                        {item.isVideo ? "Video" : "Image"} &bull; {formatBytes(item.uploadFile.size)}
                        {item.edited && (
                          <span className="ml-1.5 font-semibold text-emerald-700">Cropped/Resized</span>
                        )}
                      </p>
                      <div className="mt-1 flex flex-wrap items-center gap-1.5">
                        {!item.isVideo && (
                          <button
                            type="button"
                            onClick={() =>
                              setActiveCropId((prev) => (prev === item.id ? null : item.id))
                            }
                            className="inline-flex items-center gap-1 rounded border border-brand-200 bg-brand-50 px-2 py-0.5 text-[11px] font-semibold text-brand-900 hover:bg-brand-100"
                          >
                            <Crop className="h-3 w-3" />
                            {activeCropId === item.id ? "Editing" : "Crop & Resize"}
                          </button>
                        )}
                        <button
                          type="button"
                          disabled={idx === 0}
                          onClick={() => moveItem(idx, -1)}
                          className="rounded border border-surface-border p-0.5 text-ink-muted hover:text-ink disabled:opacity-30"
                          aria-label="Move slide up"
                        >
                          <ArrowUp className="h-3 w-3" />
                        </button>
                        <button
                          type="button"
                          disabled={idx === queuedItems.length - 1}
                          onClick={() => moveItem(idx, 1)}
                          className="rounded border border-surface-border p-0.5 text-ink-muted hover:text-ink disabled:opacity-30"
                          aria-label="Move slide down"
                        >
                          <ArrowDown className="h-3 w-3" />
                        </button>
                        <button
                          type="button"
                          onClick={() => removeItem(item.id)}
                          className="rounded border border-surface-border p-0.5 text-rose-600 hover:bg-rose-50"
                          aria-label="Remove item"
                        >
                          <X className="h-3 w-3" />
                        </button>
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}

          {uploadError && (
            <p className="mt-2 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
              {uploadError}
            </p>
          )}
        </div>

        {activeCropItem && (
          <div className="sm:col-span-2">
            <ImageCropResizeEditor
              ref={cropperRef}
              file={activeCropItem.sourceFile}
              defaultPreset={placement === "PROMO" ? "promo" : "hero"}
              onApply={(edited) => {
                applyEditedFileToItem(activeCropItem.id, edited);
                setActiveCropId(null);
                notify("Image cropped & resized — ready to publish!");
              }}
              onCancel={() => setActiveCropId(null)}
            />
          </div>
        )}

        <div className="flex items-center gap-3 sm:col-span-2">
          <Button type="submit" loading={creating}>
            {queuedItems.length > 1
              ? `Upload & Publish ${queuedItems.length} Slides`
              : "Upload & Publish Banner"}
          </Button>
          {uploadStatus && <span className="text-xs text-ink-muted">{uploadStatus}</span>}
        </div>
      </form>

      <div className="grid gap-4 md:grid-cols-2">
        {banners.map((b) => (
          <div key={b.id} className="overflow-hidden rounded-2xl border border-surface-border bg-white">
            {isVideoUrl(b.imageUrl) ? (
              <video
                src={b.imageUrl}
                controls
                preload="metadata"
                className="h-44 w-full bg-black object-contain"
              />
            ) : (
              <img src={b.imageUrl} alt={b.title} className="h-44 w-full bg-white object-contain" />
            )}
            <div className="flex items-center justify-between p-4">
              <div>
                <Badge tone={b.placement === "VIDEO" ? "neutral" : "brand"}>{b.placement}</Badge>
                <p className="mt-1 font-semibold text-ink">{b.title}</p>
                {b.subtitle && <p className="text-xs text-ink-muted">{b.subtitle}</p>}
              </div>
              <button
                type="button"
                onClick={() =>
                  adminService.deleteBanner(b.id).then(() => {
                    notify("Banner deleted", "info");
                    load();
                  })
                }
                className="rounded-lg p-2 text-rose-600 hover:bg-rose-50"
                aria-label="Delete banner"
              >
                <Trash2 className="h-4 w-4" />
              </button>
            </div>
          </div>
        ))}
      </div>

      <section className="rounded-2xl border border-surface-border bg-white p-5">
        <h2 className="text-lg font-semibold text-ink">Homepage Merchandising Sections</h2>
        <div className="mt-4 divide-y divide-surface-border">
          {sections.map((s) => (
            <div key={s.id} className="flex flex-wrap items-center justify-between gap-3 py-3 text-sm">
              <div>
                <p className="font-semibold text-ink">
                  {s.title} <span className="text-xs text-ink-subtle">({s.sectionKey})</span>
                </p>
                <p className="text-xs text-ink-muted">{s.subtitle}</p>
              </div>
              <Button size="sm" variant="outline" onClick={() => handleToggleSection(s)}>
                {s.active ? "Active (Disable)" : "Hidden (Enable)"}
              </Button>
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
