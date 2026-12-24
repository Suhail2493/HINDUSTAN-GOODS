"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { ArrowRight, ChevronLeft, ChevronRight, Sparkles } from "lucide-react";
import type { BannerDto } from "@/types";
import { isVideoUrl } from "@/lib/format";

/**
 * Interactive Hero Slide View supporting multiple image and video banners.
 */
export function HeroBannerSlider({ banners }: { banners: BannerDto[] }) {
  const [activeIndex, setActiveIndex] = useState(0);
  const [paused, setPaused] = useState(false);

  const count = banners.length;
  const safeIndex = count > 0 ? activeIndex % count : 0;
  const current = count > 0 ? banners[safeIndex] : null;
  const currentIsVideo = isVideoUrl(current?.imageUrl);

  useEffect(() => {
    if (count <= 1 || paused || currentIsVideo) return;
    const timer = setInterval(() => {
      setActiveIndex((prev) => (prev + 1) % count);
    }, 5000);
    return () => clearInterval(timer);
  }, [count, paused, currentIsVideo]);

  const goPrev = () => {
    if (count <= 1) return;
    setActiveIndex((prev) => (prev - 1 + count) % count);
  };

  const goNext = () => {
    if (count <= 1) return;
    setActiveIndex((prev) => (prev + 1) % count);
  };

  return (
    <section
      className="relative overflow-hidden bg-brand-50"
      onMouseEnter={() => setPaused(true)}
      onMouseLeave={() => setPaused(false)}
    >
      <div className="mx-auto grid max-w-7xl items-center gap-5 px-3 py-6 sm:gap-8 sm:px-6 sm:py-10 md:grid-cols-2 md:py-16 lg:px-8 lg:py-20">
        <div className="min-w-0">
          <span className="inline-flex items-center gap-1.5 rounded-full bg-brand-200/70 px-3 py-1 text-xs font-semibold text-brand-950">
            <Sparkles className="h-3.5 w-3.5" />
            {current?.badgeText || "New Season Essentials"}
          </span>
          <h1 className="mt-3 font-serif text-2xl font-bold leading-tight tracking-tight text-ink sm:mt-4 sm:text-4xl lg:text-5xl">
            {current?.title || "Objects crafted to elevate every daily ritual."}
          </h1>
          <p className="mt-3 max-w-xl text-sm leading-relaxed text-ink-muted sm:mt-4 sm:text-base">
            {current?.subtitle ||
              "Explore precision audio, full-grain everyday carry, architectural lighting, and desk essentials — backed by instant prepaid checkout."}
          </p>
          <div className="mt-5 flex flex-col gap-2.5 sm:mt-6 sm:flex-row sm:flex-wrap sm:gap-3">
            <Link
              href={current?.ctaUrl || "/products"}
              className="inline-flex min-h-[44px] w-full items-center justify-center gap-2 rounded-xl bg-ink px-6 py-3 text-sm font-semibold text-white transition hover:bg-neutral-800 sm:w-auto"
            >
              {current?.ctaLabel || "Shop Collection"}
              <ArrowRight className="h-4 w-4" />
            </Link>
            <Link
              href="/products?discounted=true"
              className="inline-flex min-h-[44px] w-full items-center justify-center rounded-xl border border-surface-border bg-white px-5 py-3 text-sm font-semibold text-ink transition hover:bg-surface-muted sm:w-auto"
            >
              View Offers
            </Link>
          </div>

          {count > 1 && (
            <div className="mt-6 flex items-center gap-3">
              <button
                type="button"
                onClick={goPrev}
                aria-label="Previous slide"
                className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-surface-border bg-white text-ink shadow-sm transition hover:bg-surface-muted"
              >
                <ChevronLeft className="h-4 w-4" />
              </button>
              <div className="flex items-center gap-1.5" role="tablist" aria-label="Hero slides">
                {banners.map((b, idx) => (
                  <button
                    key={b.id}
                    type="button"
                    role="tab"
                    aria-selected={idx === safeIndex}
                    aria-label={`Go to slide ${idx + 1}: ${b.title}`}
                    onClick={() => setActiveIndex(idx)}
                    className={`h-2 rounded-full transition-all ${
                      idx === safeIndex ? "w-7 bg-ink" : "w-2 bg-brand-300 hover:bg-brand-500"
                    }`}
                  />
                ))}
              </div>
              <button
                type="button"
                onClick={goNext}
                aria-label="Next slide"
                className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-surface-border bg-white text-ink shadow-sm transition hover:bg-surface-muted"
              >
                <ChevronRight className="h-4 w-4" />
              </button>
              <span className="text-xs font-medium text-ink-muted">
                {safeIndex + 1} / {count}
              </span>
            </div>
          )}
        </div>

        <div className="relative min-w-0 overflow-hidden rounded-2xl border border-brand-200/60 bg-white p-2 shadow-card sm:rounded-3xl sm:p-3">
          {current?.imageUrl ? (
            <div className="relative">
              {currentIsVideo ? (
                <video
                  key={current.id}
                  src={current.imageUrl}
                  controls
                  autoPlay
                  muted
                  loop
                  playsInline
                  className="aspect-[4/3] w-full rounded-2xl bg-black object-contain"
                />
              ) : (
                <picture>
                  {current.mobileImageUrl && (
                    <source media="(max-width: 767px)" srcSet={current.mobileImageUrl} />
                  )}
                  <img
                    key={current.id}
                    src={current.imageUrl}
                    alt={current.title}
                    className="aspect-[4/3] w-full rounded-2xl bg-white object-contain"
                  />
                </picture>
              )}

              {count > 1 && (
                <>
                  <button
                    type="button"
                    onClick={goPrev}
                    aria-label="Previous hero banner"
                    className="absolute left-2 top-1/2 -translate-y-1/2 rounded-full bg-white/90 p-1.5 text-ink shadow-md backdrop-blur transition hover:bg-white sm:left-3 sm:p-2"
                  >
                    <ChevronLeft className="h-4 w-4" />
                  </button>
                  <button
                    type="button"
                    onClick={goNext}
                    aria-label="Next hero banner"
                    className="absolute right-2 top-1/2 -translate-y-1/2 rounded-full bg-white/90 p-1.5 text-ink shadow-md backdrop-blur transition hover:bg-white sm:right-3 sm:p-2"
                  >
                    <ChevronRight className="h-4 w-4" />
                  </button>
                </>
              )}
            </div>
          ) : (
            <div className="flex aspect-[4/3] flex-col items-center justify-center rounded-2xl bg-gradient-to-br from-brand-100 via-brand-50 to-white p-8 text-center">
              <p className="font-serif text-2xl font-bold text-brand-950">Hindustan Goods</p>
              <p className="mt-2 max-w-xs text-sm text-brand-800">
                Admin-managed slideshow banners &amp; product galleries powered by Hindustan Goods CMS.
              </p>
            </div>
          )}

          {count > 1 && (
            <div className="mt-3 flex gap-2 overflow-x-auto pb-1">
              {banners.map((b, idx) => (
                <button
                  key={b.id}
                  type="button"
                  onClick={() => setActiveIndex(idx)}
                  className={`relative h-14 w-20 shrink-0 overflow-hidden rounded-xl border-2 transition ${
                    idx === safeIndex ? "border-ink" : "border-transparent opacity-70 hover:opacity-100"
                  }`}
                  aria-label={`Select slide ${idx + 1}`}
                >
                  {isVideoUrl(b.imageUrl) ? (
                    <video
                      src={b.imageUrl}
                      muted
                      preload="metadata"
                      className="h-full w-full bg-black object-cover"
                    />
                  ) : (
                    <img src={b.imageUrl} alt={b.title} className="h-full w-full bg-white object-contain" />
                  )}
                </button>
              ))}
            </div>
          )}
        </div>
      </div>
    </section>
  );
}
