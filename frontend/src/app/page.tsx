import React from "react";
import Link from "next/link";
import { ArrowRight, PlayCircle, ShieldCheck, Truck, Star } from "lucide-react";
import { ProductCard } from "@/components/products/ProductCard";
import { AboutFounderSection } from "@/components/store/AboutFounderSection";
import { HeroBannerSlider } from "@/components/store/HeroBannerSlider";
import { isVideoUrl } from "@/lib/format";
import type { HomepagePayloadDto } from "@/types";

const API_URL = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080/api/v1";

export const dynamic = "force-dynamic";

async function fetchHomepage(): Promise<HomepagePayloadDto | null> {
  try {
    const res = await fetch(`${API_URL}/cms/homepage`, {
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) return null;
    const json = await res.json();
    return json.data as HomepagePayloadDto;
  } catch {
    return null;
  }
}

export default async function HomePage() {
  const data = await fetchHomepage();
  const heroBanners = data?.banners?.filter((b) => b.placement === "HERO") || [];
  const promoBanners = data?.banners?.filter((b) => b.placement === "PROMO") || [];
  const videoBanners = data?.banners?.filter((b) => b.placement === "VIDEO") || [];

  return (
    <div className="bg-surface">
      {/* Hero Slide View Section */}
      <HeroBannerSlider banners={heroBanners} />

      {/* Trust Strip */}
      <section className="border-y border-surface-border bg-white">
        <div className="mx-auto grid max-w-7xl gap-4 px-4 py-6 sm:grid-cols-3 sm:px-6 lg:px-8">
          <div className="flex items-center gap-3">
            <ShieldCheck className="h-6 w-6 shrink-0 text-brand-600" />
            <div>
              <p className="text-sm font-semibold text-ink">100% Prepaid Security</p>
              <p className="text-xs text-ink-muted">Verified UPI, Cards &amp; NetBanking via Razorpay</p>
            </div>
          </div>
          <div className="flex items-center gap-3">
            <Truck className="h-6 w-6 shrink-0 text-brand-600" />
            <div>
              <p className="text-sm font-semibold text-ink">Tracked Express Dispatch</p>
              <p className="text-xs text-ink-muted">Free shipping above ₹1,499 with live tracking</p>
            </div>
          </div>
          <div className="flex items-center gap-3">
            <Star className="h-6 w-6 shrink-0 text-brand-600" />
            <div>
              <p className="text-sm font-semibold text-ink">Verified Buyer Reviews</p>
              <p className="text-xs text-ink-muted">Authentic ratings from confirmed purchases only</p>
            </div>
          </div>
        </div>
      </section>

      {/* Featured Categories */}
      {data && data.featuredCategories.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-12 sm:px-6 lg:px-8">
          <div className="flex items-end justify-between gap-4">
            <div>
              <h2 className="font-serif text-2xl font-bold text-ink sm:text-3xl">Featured Categories</h2>
              <p className="mt-1 text-sm text-ink-muted">Curated collections designed for modern living</p>
            </div>
            <Link href="/products" className="text-sm font-semibold text-brand-700 hover:underline">
              Explore all
            </Link>
          </div>

          <div className="mt-6 grid grid-cols-2 gap-3 sm:gap-4 md:grid-cols-4">
            {data.featuredCategories.map((cat) => (
              <Link
                key={cat.id}
                href={`/category/${cat.slug}`}
                className="group overflow-hidden rounded-2xl border border-surface-border bg-white p-4 transition hover:border-brand-300 hover:shadow-soft"
              >
                <div className="aspect-[16/10] overflow-hidden rounded-xl bg-brand-50">
                  {cat.imageUrl ? (
                    <img
                      src={cat.imageUrl}
                      alt={cat.name}
                      loading="lazy"
                      className="h-full w-full object-cover transition duration-300 group-hover:scale-105"
                    />
                  ) : (
                    <div className="flex h-full items-center justify-center font-serif text-lg font-bold text-brand-900">
                      {cat.name.charAt(0)}
                    </div>
                  )}
                </div>
                <h3 className="mt-3 text-sm font-semibold text-ink sm:text-base">{cat.name}</h3>
                {cat.description && (
                  <p className="mt-0.5 line-clamp-1 text-xs text-ink-muted">{cat.description}</p>
                )}
              </Link>
            ))}
          </div>
        </section>
      )}

      {/* Dynamic Homepage Product Sections (Trending, Bestsellers, New Arrivals, Discounted, Recommended) */}
      {data?.sections
        .filter((s) => s.products.length > 0)
        .map((section) => (
          <section key={section.sectionKey} className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
            <div className="flex items-end justify-between gap-4">
              <div>
                <h2 className="font-serif text-2xl font-bold text-ink">{section.title}</h2>
                {section.subtitle && <p className="mt-1 text-sm text-ink-muted">{section.subtitle}</p>}
              </div>
              <Link href="/products" className="text-sm font-semibold text-brand-700 hover:underline">
                View all
              </Link>
            </div>

            <div className="mt-6 grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4">
              {section.products.map((product) => (
                <ProductCard key={product.id} product={product} />
              ))}
            </div>
          </section>
        ))}

      {/* Promotional Banners */}
      {promoBanners.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-8 sm:px-6 lg:px-8">
          <div className="grid gap-4 md:grid-cols-2">
            {promoBanners.map((b) => (
              <Link
                key={b.id}
                href={b.ctaUrl || "/products"}
                className="group relative overflow-hidden rounded-2xl border border-surface-border bg-ink text-white"
              >
                {isVideoUrl(b.imageUrl) ? (
                  <video
                    src={b.imageUrl}
                    muted
                    autoPlay
                    loop
                    playsInline
                    className="h-56 w-full object-cover opacity-75"
                  />
                ) : (
                  <img
                    src={b.imageUrl}
                    alt={b.title}
                    className="h-56 w-full bg-white object-contain opacity-90 transition duration-300 group-hover:scale-105"
                  />
                )}
                <div className="absolute inset-0 flex flex-col justify-end bg-gradient-to-t from-black/80 via-black/30 to-transparent p-6">
                  <h3 className="font-serif text-xl font-bold">{b.title}</h3>
                  {b.subtitle && <p className="mt-1 text-sm text-neutral-200">{b.subtitle}</p>}
                </div>
              </Link>
            ))}
          </div>
        </section>
      )}

      {/* Video Showcase Section */}
      {videoBanners.length > 0 && (
        <section className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8">
          <div className="flex items-end justify-between gap-4">
            <div>
              <span className="inline-flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-brand-700">
                <PlayCircle className="h-4 w-4" />
                In Motion
              </span>
              <h2 className="mt-1 font-serif text-2xl font-bold text-ink sm:text-3xl">
                Product &amp; Brand Videos
              </h2>
            </div>
            <Link href="/products" className="text-sm font-semibold text-brand-700 hover:underline">
              Shop featured
            </Link>
          </div>

          <div className="mt-6 grid gap-6 md:grid-cols-2">
            {videoBanners.map((v) => (
              <div
                key={v.id}
                className="overflow-hidden rounded-2xl border border-surface-border bg-white shadow-card"
              >
                {isVideoUrl(v.imageUrl) ? (
                  <video
                    src={v.imageUrl}
                    controls
                    playsInline
                    preload="metadata"
                    className="aspect-video w-full bg-black object-contain"
                  />
                ) : (
                  <img
                    src={v.imageUrl}
                    alt={v.title}
                    className="aspect-video w-full bg-white object-contain"
                  />
                )}
                <div className="flex items-center justify-between gap-4 p-4">
                  <div>
                    <h3 className="font-serif text-lg font-bold text-ink">{v.title}</h3>
                    {v.subtitle && <p className="mt-0.5 text-sm text-ink-muted">{v.subtitle}</p>}
                  </div>
                  {v.ctaUrl && (
                    <Link
                      href={v.ctaUrl}
                      className="inline-flex shrink-0 items-center gap-1.5 rounded-xl bg-ink px-4 py-2 text-xs font-semibold text-white hover:bg-neutral-800"
                    >
                      {v.ctaLabel || "Explore"} <ArrowRight className="h-3.5 w-3.5" />
                    </Link>
                  )}
                </div>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* About the Founder */}
      <AboutFounderSection showAboutLink />

      {/* Customer Testimonials */}
      <section className="bg-surface-muted py-12">
        <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
          <h2 className="font-serif text-2xl font-bold text-ink">Trusted by Discerning Buyers</h2>
          <div className="mt-6 grid gap-4 md:grid-cols-3">
            {[
              {
                quote: "Seamless UPI checkout and the leather wallet finish exceeded expectations. Delivered in two days.",
                author: "Rohan M. — Bengaluru",
              },
              {
                quote: "Every product photo matches what arrives in the box. Clear tracking updates at every step.",
                author: "Ananya K. — Mumbai",
              },
              {
                quote: "The walnut monitor riser transformed my desk setup. Solid build quality and careful packaging.",
                author: "Vikram S. — Hyderabad",
              },
            ].map((t, i) => (
              <blockquote
                key={i}
                className="rounded-2xl border border-surface-border bg-white p-5 shadow-sm"
              >
                <div className="flex gap-1 text-amber-400">
                  {Array.from({ length: 5 }).map((_, idx) => (
                    <Star key={idx} className="h-4 w-4 fill-current" />
                  ))}
                </div>
                <p className="mt-3 text-sm leading-relaxed text-ink">&ldquo;{t.quote}&rdquo;</p>
                <footer className="mt-3 text-xs font-semibold text-ink-muted">{t.author}</footer>
              </blockquote>
            ))}
          </div>
        </div>
      </section>
    </div>
  );
}
