"use client";

import React, { forwardRef, useEffect, useImperativeHandle, useMemo, useRef, useState } from "react";
import { Crop, Lock, RotateCcw, Scaling, Unlock, ZoomIn } from "lucide-react";
import { Button } from "@/components/common/ui";
import { formatBytes } from "@/lib/format";

export type AspectPresetKey = "original" | "hero" | "promo" | "wide" | "square";

const ASPECT_PRESETS: Array<{ key: AspectPresetKey; label: string; ratio: number | null }> = [
  { key: "hero", label: "Hero (4:3)", ratio: 4 / 3 },
  { key: "promo", label: "Promo (16:9)", ratio: 16 / 9 },
  { key: "wide", label: "Wide (21:9)", ratio: 21 / 9 },
  { key: "square", label: "Square (1:1)", ratio: 1 },
  { key: "original", label: "Original", ratio: null },
];

export interface ImageCropResizeEditorProps {
  file: File;
  defaultPreset?: AspectPresetKey;
  onApply: (editedFile: File) => void;
  onCancel?: () => void;
}

export interface ImageCropResizeEditorHandle {
  applyChanges: () => Promise<File | null>;
}

/**
 * Interactive client-side image crop (pan + zoom + aspect presets) and resize editor
 * powered by HTML5 Canvas.
 */
export const ImageCropResizeEditor = forwardRef<
  ImageCropResizeEditorHandle,
  ImageCropResizeEditorProps
>(function ImageCropResizeEditor(
  { file, defaultPreset = "hero", onApply, onCancel },
  ref
) {
  const viewportRef = useRef<HTMLDivElement | null>(null);
  const dragStateRef = useRef<{
    startX: number;
    startY: number;
    startPanX: number;
    startPanY: number;
  } | null>(null);

  const [objectUrl, setObjectUrl] = useState<string>("");
  const [naturalSize, setNaturalSize] = useState<{ width: number; height: number } | null>(null);
  const [preset, setPreset] = useState<AspectPresetKey>(defaultPreset);
  const [fitMode, setFitMode] = useState<"cover" | "contain">("contain");
  const [zoom, setZoom] = useState<number>(1);
  const [pan, setPan] = useState<{ x: number; y: number }>({ x: 0.5, y: 0.5 });
  const [lockAspect, setLockAspect] = useState<boolean>(true);
  const [outputWidth, setOutputWidth] = useState<number>(1200);
  const [outputHeight, setOutputHeight] = useState<number>(900);
  const [outputFormat, setOutputFormat] = useState<"image/jpeg" | "image/png" | "image/webp">(
    file.type === "image/png" ? "image/png" : file.type === "image/webp" ? "image/webp" : "image/jpeg"
  );
  const [processing, setProcessing] = useState<boolean>(false);
  const [appliedInfo, setAppliedInfo] = useState<string | null>(null);

  useEffect(() => {
    const url = URL.createObjectURL(file);
    setObjectUrl(url);
    setNaturalSize(null);
    setFitMode("contain");
    setZoom(1);
    setPan({ x: 0.5, y: 0.5 });
    setAppliedInfo(null);
    return () => URL.revokeObjectURL(url);
  }, [file]);

  useEffect(() => {
    setPreset(defaultPreset);
  }, [defaultPreset]);

  const targetAspect = useMemo(() => {
    const found = ASPECT_PRESETS.find((p) => p.key === preset);
    if (found?.ratio) return found.ratio;
    if (naturalSize && naturalSize.height > 0) {
      return naturalSize.width / naturalSize.height;
    }
    return 16 / 9;
  }, [preset, naturalSize]);

  // Compute crop rectangle in natural image pixels
  const cropRect = useMemo(() => {
    if (!naturalSize || naturalSize.width <= 0 || naturalSize.height <= 0) {
      return null;
    }
    const natW = naturalSize.width;
    const natH = naturalSize.height;
    const natAspect = natW / natH;

    if (fitMode === "contain") {
      // Fit entire image inside targetAspect without cutting edges
      const baseW = natAspect > targetAspect ? natW : natH * targetAspect;
      const baseH = natAspect > targetAspect ? natW / targetAspect : natH;
      const cropW = Math.max(1, baseW / zoom);
      const cropH = Math.max(1, baseH / zoom);
      const srcX = (natW - cropW) / 2;
      const srcY = (natH - cropH) / 2;
      return { natW, natH, cropW, cropH, maxOffsetX: 0, maxOffsetY: 0, srcX, srcY };
    }

    const baseCropW = natAspect > targetAspect ? natH * targetAspect : natW;
    const baseCropH = natAspect > targetAspect ? natH : natW / targetAspect;

    const cropW = Math.max(1, baseCropW / zoom);
    const cropH = Math.max(1, baseCropH / zoom);

    const maxOffsetX = Math.max(0, natW - cropW);
    const maxOffsetY = Math.max(0, natH - cropH);

    const srcX = pan.x * maxOffsetX;
    const srcY = pan.y * maxOffsetY;

    return { natW, natH, cropW, cropH, maxOffsetX, maxOffsetY, srcX, srcY };
  }, [naturalSize, targetAspect, fitMode, zoom, pan]);

  // Sync default output dimensions when image loads or aspect preset changes
  useEffect(() => {
    if (!naturalSize) return;
    const defaultW = Math.min(naturalSize.width, preset === "promo" || preset === "wide" ? 1400 : 1200);
    const safeW = Math.max(200, defaultW);
    setOutputWidth(safeW);
    setOutputHeight(Math.max(1, Math.round(safeW / targetAspect)));
  }, [naturalSize, preset, targetAspect]);

  const handleImageLoad = (e: React.SyntheticEvent<HTMLImageElement>) => {
    const img = e.currentTarget;
    if (img.naturalWidth > 0 && img.naturalHeight > 0) {
      setNaturalSize({ width: img.naturalWidth, height: img.naturalHeight });
    }
  };

  const handleWidthChange = (val: number) => {
    const clamped = Math.max(16, Math.min(4096, Math.round(val) || 16));
    setOutputWidth(clamped);
    if (lockAspect) {
      setOutputHeight(Math.max(16, Math.round(clamped / targetAspect)));
    }
    setAppliedInfo(null);
  };

  const handleHeightChange = (val: number) => {
    const clamped = Math.max(16, Math.min(4096, Math.round(val) || 16));
    setOutputHeight(clamped);
    if (lockAspect) {
      setOutputWidth(Math.max(16, Math.round(clamped * targetAspect)));
    }
    setAppliedInfo(null);
  };

  const applyQuickWidth = (width: number) => {
    const clamped = Math.max(16, Math.min(4096, width));
    setOutputWidth(clamped);
    setOutputHeight(Math.max(16, Math.round(clamped / targetAspect)));
    setAppliedInfo(null);
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!cropRect) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    dragStateRef.current = {
      startX: e.clientX,
      startY: e.clientY,
      startPanX: pan.x,
      startPanY: pan.y,
    };
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!dragStateRef.current || !cropRect || !viewportRef.current) return;
    const rect = viewportRef.current.getBoundingClientRect();
    if (rect.width <= 0 || rect.height <= 0) return;

    const dx = e.clientX - dragStateRef.current.startX;
    const dy = e.clientY - dragStateRef.current.startY;

    let nextX = dragStateRef.current.startPanX;
    let nextY = dragStateRef.current.startPanY;

    if (cropRect.maxOffsetX > 0) {
      const natDeltaX = dx * (cropRect.cropW / rect.width);
      nextX = Math.max(0, Math.min(1, dragStateRef.current.startPanX - natDeltaX / cropRect.maxOffsetX));
    }
    if (cropRect.maxOffsetY > 0) {
      const natDeltaY = dy * (cropRect.cropH / rect.height);
      nextY = Math.max(0, Math.min(1, dragStateRef.current.startPanY - natDeltaY / cropRect.maxOffsetY));
    }

    setPan({ x: nextX, y: nextY });
    setAppliedInfo(null);
  };

  const handlePointerUp = () => {
    dragStateRef.current = null;
  };

  const handleReset = () => {
    setPreset(defaultPreset);
    setFitMode("contain");
    setZoom(1);
    setPan({ x: 0.5, y: 0.5 });
    setLockAspect(true);
    setAppliedInfo(null);
    if (naturalSize) {
      const found = ASPECT_PRESETS.find((p) => p.key === defaultPreset);
      const ratio = found?.ratio || naturalSize.width / naturalSize.height;
      const w = Math.max(200, Math.min(naturalSize.width, defaultPreset === "promo" || defaultPreset === "wide" ? 1400 : 1200));
      setOutputWidth(w);
      setOutputHeight(Math.max(1, Math.round(w / ratio)));
    }
  };

  const exportCroppedFile = async (): Promise<File | null> => {
    if (!cropRect || !objectUrl) return null;
    setProcessing(true);
    try {
      const img = new Image();
      await new Promise<void>((resolve, reject) => {
        img.onload = () => resolve();
        img.onerror = () => reject(new Error("Failed to load image for cropping"));
        img.src = objectUrl;
      });

      const canvas = document.createElement("canvas");
      canvas.width = outputWidth;
      canvas.height = outputHeight;
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas 2D context unavailable");

      if (outputFormat === "image/jpeg" || fitMode === "contain") {
        ctx.fillStyle = "#ffffff";
        ctx.fillRect(0, 0, outputWidth, outputHeight);
      }

      ctx.imageSmoothingEnabled = true;
      ctx.imageSmoothingQuality = "high";
      if (fitMode === "contain") {
        const scale = Math.min(outputWidth / cropRect.natW, outputHeight / cropRect.natH) * zoom;
        const dw = cropRect.natW * scale;
        const dh = cropRect.natH * scale;
        const dx = (outputWidth - dw) / 2;
        const dy = (outputHeight - dh) / 2;
        ctx.drawImage(img, 0, 0, cropRect.natW, cropRect.natH, dx, dy, dw, dh);
      } else {
        ctx.drawImage(
          img,
          cropRect.srcX,
          cropRect.srcY,
          cropRect.cropW,
          cropRect.cropH,
          0,
          0,
          outputWidth,
          outputHeight
        );
      }

      const blob = await new Promise<Blob>((resolve, reject) => {
        canvas.toBlob(
          (b) => (b ? resolve(b) : reject(new Error("Image export failed"))),
          outputFormat,
          0.9
        );
      });

      const ext = outputFormat === "image/png" ? "png" : outputFormat === "image/webp" ? "webp" : "jpg";
      const stem = file.name.replace(/\.[^.]+$/, "") || "banner";
      const editedFile = new File([blob], `${stem}-edited.${ext}`, {
        type: outputFormat,
        lastModified: Date.now(),
      });

      setAppliedInfo(`${outputWidth} × ${outputHeight}px (${formatBytes(editedFile.size)})`);
      return editedFile;
    } finally {
      setProcessing(false);
    }
  };

  useImperativeHandle(ref, () => ({
    applyChanges: exportCroppedFile,
  }));

  const handleApplyCropAndResize = async () => {
    const editedFile = await exportCroppedFile();
    if (editedFile) {
      onApply(editedFile);
    }
  };

  const previewStyle: React.CSSProperties = cropRect
    ? {
        width: `${(cropRect.natW / cropRect.cropW) * 100}%`,
        height: `${(cropRect.natH / cropRect.cropH) * 100}%`,
        left: `${-(cropRect.srcX / cropRect.cropW) * 100}%`,
        top: `${-(cropRect.srcY / cropRect.cropH) * 100}%`,
      }
    : { width: "100%", height: "100%", left: 0, top: 0 };

  return (
    <div className="min-w-0 rounded-2xl border border-brand-200 bg-brand-50/50 p-3 sm:p-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Crop className="h-4 w-4 text-brand-700" />
          <h3 className="text-sm font-semibold text-ink">Crop &amp; Resize Image</h3>
          {naturalSize && (
            <span className="text-xs text-ink-muted">
              Original: {naturalSize.width} &times; {naturalSize.height}px ({formatBytes(file.size)})
            </span>
          )}
        </div>
        <div className="flex items-center gap-2">
          {appliedInfo && (
            <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[11px] font-semibold text-emerald-800">
              Applied: {appliedInfo}
            </span>
          )}
          <button
            type="button"
            onClick={handleReset}
            className="inline-flex items-center gap-1 rounded-lg border border-surface-border bg-white px-2.5 py-1 text-xs font-medium text-ink-muted hover:bg-surface-muted hover:text-ink"
          >
            <RotateCcw className="h-3 w-3" /> Reset
          </button>
          {onCancel && (
            <button
              type="button"
              onClick={onCancel}
              className="rounded-lg px-2 py-1 text-xs font-medium text-ink-muted hover:text-ink"
            >
              Close
            </button>
          )}
        </div>
      </div>

      <div className="mt-4 grid gap-5 lg:grid-cols-12">
        {/* Interactive Crop Viewport */}
        <div className="min-w-0 lg:col-span-7">
          <div className="flex items-center justify-center rounded-xl border border-surface-border bg-neutral-900/90 p-3">
            <div
              ref={viewportRef}
              onPointerDown={handlePointerDown}
              onPointerMove={handlePointerMove}
              onPointerUp={handlePointerUp}
              onPointerCancel={handlePointerUp}
              style={{ aspectRatio: String(targetAspect) }}
              className={`relative w-full max-h-[300px] touch-none overflow-hidden rounded-lg border-2 border-dashed border-white/80 ${
                fitMode === "contain" ? "bg-white" : "cursor-grab bg-neutral-800 active:cursor-grabbing"
              }`}
              aria-label="Interactive crop viewport — drag to reposition image"
            >
              {objectUrl && (
                <img
                  src={objectUrl}
                  alt="Crop preview"
                  onLoad={handleImageLoad}
                  draggable={false}
                  style={previewStyle}
                  className="pointer-events-none absolute max-w-none select-none"
                />
              )}
              {/* Rule-of-thirds overlay grid */}
              <div className="pointer-events-none absolute inset-0 grid grid-cols-3 grid-rows-3">
                {Array.from({ length: 9 }).map((_, idx) => (
                  <div key={idx} className="border border-white/15" />
                ))}
              </div>
            </div>
          </div>
          <p className="mt-1.5 text-[11px] text-ink-muted">
            Drag inside the frame to adjust crop position. Use zoom and aspect presets on the right.
          </p>
        </div>

        {/* Crop & Resize Controls */}
        <div className="space-y-4 lg:col-span-5">
          {/* Fit Mode Toggle */}
          <div>
            <label className="text-xs font-semibold text-ink">Framing Mode</label>
            <div className="mt-1.5 grid grid-cols-2 gap-1.5">
              <button
                type="button"
                onClick={() => {
                  setFitMode("contain");
                  setZoom(1);
                  setAppliedInfo(null);
                }}
                className={`rounded-lg border px-2.5 py-1.5 text-xs font-medium transition ${
                  fitMode === "contain"
                    ? "border-ink bg-ink text-white"
                    : "border-surface-border bg-white text-ink-muted hover:bg-surface-muted hover:text-ink"
                }`}
              >
                Fit Full Image (No Cut)
              </button>
              <button
                type="button"
                onClick={() => {
                  setFitMode("cover");
                  setZoom(1);
                  setPan({ x: 0.5, y: 0.5 });
                  setAppliedInfo(null);
                }}
                className={`rounded-lg border px-2.5 py-1.5 text-xs font-medium transition ${
                  fitMode === "cover"
                    ? "border-ink bg-ink text-white"
                    : "border-surface-border bg-white text-ink-muted hover:bg-surface-muted hover:text-ink"
                }`}
              >
                Fill &amp; Crop (Drag)
              </button>
            </div>
          </div>

          {/* Aspect Ratio Presets */}
          <div>
            <label className="text-xs font-semibold text-ink">Crop Aspect Ratio</label>
            <div className="mt-1.5 flex flex-wrap gap-1.5">
              {ASPECT_PRESETS.map((p) => (
                <button
                  key={p.key}
                  type="button"
                  onClick={() => {
                    setPreset(p.key);
                    setPan({ x: 0.5, y: 0.5 });
                    setAppliedInfo(null);
                  }}
                  className={`rounded-lg border px-2.5 py-1 text-xs font-medium transition ${
                    preset === p.key
                      ? "border-ink bg-ink text-white"
                      : "border-surface-border bg-white text-ink-muted hover:bg-surface-muted hover:text-ink"
                  }`}
                >
                  {p.label}
                </button>
              ))}
            </div>
          </div>

          {/* Zoom Slider */}
          <div>
            <div className="flex items-center justify-between text-xs">
              <label htmlFor="crop-zoom" className="flex items-center gap-1.5 font-semibold text-ink">
                <ZoomIn className="h-3.5 w-3.5 text-brand-700" />
                Zoom
              </label>
              <span className="font-mono text-ink-muted">{zoom.toFixed(2)}x</span>
            </div>
            <input
              id="crop-zoom"
              type="range"
              min={fitMode === "contain" ? 0.75 : 1}
              max={3}
              step={0.05}
              value={zoom}
              onChange={(e) => {
                setZoom(Number(e.target.value));
                setAppliedInfo(null);
              }}
              className="mt-1.5 w-full accent-brand-700"
            />
          </div>

          {/* Output Resize Dimensions */}
          <div>
            <div className="flex items-center justify-between">
              <span className="flex items-center gap-1.5 text-xs font-semibold text-ink">
                <Scaling className="h-3.5 w-3.5 text-brand-700" />
                Resize Output (px)
              </span>
              <button
                type="button"
                onClick={() => setLockAspect((v) => !v)}
                className="inline-flex items-center gap-1 text-[11px] font-medium text-brand-700 hover:underline"
              >
                {lockAspect ? <Lock className="h-3 w-3" /> : <Unlock className="h-3 w-3" />}
                {lockAspect ? "Aspect locked" : "Free resize"}
              </button>
            </div>

            <div className="mt-1.5 grid grid-cols-2 gap-2">
              <div>
                <label htmlFor="resize-width" className="text-[11px] text-ink-muted">
                  Width (px)
                </label>
                <input
                  id="resize-width"
                  type="number"
                  min={16}
                  max={4096}
                  value={outputWidth}
                  onChange={(e) => handleWidthChange(Number(e.target.value))}
                  className="mt-0.5 h-9 w-full rounded-lg border border-surface-border bg-white px-2.5 text-sm"
                />
              </div>
              <div>
                <label htmlFor="resize-height" className="text-[11px] text-ink-muted">
                  Height (px)
                </label>
                <input
                  id="resize-height"
                  type="number"
                  min={16}
                  max={4096}
                  value={outputHeight}
                  onChange={(e) => handleHeightChange(Number(e.target.value))}
                  className="mt-0.5 h-9 w-full rounded-lg border border-surface-border bg-white px-2.5 text-sm"
                />
              </div>
            </div>

            <div className="mt-2 flex flex-wrap items-center gap-1.5">
              <span className="text-[11px] text-ink-muted">Quick width:</span>
              {[800, 1200, 1600].map((w) => (
                <button
                  key={w}
                  type="button"
                  onClick={() => applyQuickWidth(w)}
                  className="rounded border border-surface-border bg-white px-2 py-0.5 text-[11px] font-medium text-ink-muted hover:bg-surface-muted hover:text-ink"
                >
                  {w}px
                </button>
              ))}
            </div>
          </div>

          {/* Output Format & Apply Button */}
          <div className="flex flex-wrap items-end justify-between gap-2 pt-1">
            <div>
              <label htmlFor="output-format" className="text-[11px] text-ink-muted">
                Format
              </label>
              <select
                id="output-format"
                value={outputFormat}
                onChange={(e) => {
                  setOutputFormat(e.target.value as "image/jpeg" | "image/png" | "image/webp");
                  setAppliedInfo(null);
                }}
                className="mt-0.5 block h-9 rounded-lg border border-surface-border bg-white px-2.5 text-xs font-medium text-ink"
              >
                <option value="image/jpeg">JPG</option>
                <option value="image/png">PNG</option>
                <option value="image/webp">WebP</option>
              </select>
            </div>

            <Button
              type="button"
              onClick={handleApplyCropAndResize}
              loading={processing}
              disabled={!cropRect}
              className="flex-1 sm:flex-none"
            >
              <Crop className="h-4 w-4" /> Apply Crop &amp; Resize
            </Button>
          </div>
        </div>
      </div>
    </div>
  );
});
