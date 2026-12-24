"use client";

import React, { useEffect, useMemo, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Expand,
  Flag,
  Heart,
  Play,
  ShieldCheck,
  ShoppingBag,
  Star,
  X,
  Zap,
} from "lucide-react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { reviewSchema } from "@/schemas";
import { accountService, catalogService } from "@/services";
import { useAuth } from "@/contexts/AuthContext";
import { useCart } from "@/contexts/CartContext";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { formatCurrency, formatDate } from "@/lib/format";
import type {
  ProductDetailDto,
  ProductMediaDto,
  ProductReviewsSummaryDto,
  ProductSummaryDto,
  ProductVariantDto,
} from "@/types";
import { Badge, Button } from "@/components/common/ui";
import { ProductCard } from "@/components/products/ProductCard";

const RECENT_KEY = "hindustan_goods_recently_viewed";

export function ProductDetailClient({ product }: { product: ProductDetailDto }) {
  const router = useRouter();
  const { user } = useAuth();
  const { addToCart } = useCart();
  const { notify } = useToast();

  const [selectedVariant, setSelectedVariant] = useState<ProductVariantDto | null>(
    product.variants.find((v) => v.active) || null
  );
  const [activeIndex, setActiveIndex] = useState(0);
  const [zoomActive, setZoomActive] = useState(false);
  const [zoomOrigin, setZoomOrigin] = useState("50% 50%");
  const [lightboxOpen, setLightboxOpen] = useState(false);
  const [qty, setQty] = useState(1);
  const [wishlisted, setWishlisted] = useState(false);
  const [recentlyViewed, setRecentlyViewed] = useState<ProductSummaryDto[]>([]);

  const [reviewsData, setReviewsData] = useState<ProductReviewsSummaryDto | null>(null);
  const [reviewSort, setReviewSort] = useState("newest");
  const [eligibleToReview, setEligibleToReview] = useState(false);
  const [reviewImages, setReviewImages] = useState<File[]>([]);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(reviewSchema),
    defaultValues: { rating: 5, title: "", comment: "" },
  });

  // Track recently viewed in localStorage
  useEffect(() => {
    try {
      const raw = localStorage.getItem(RECENT_KEY);
      const parsed: ProductSummaryDto[] = raw ? JSON.parse(raw) : [];
      setRecentlyViewed(parsed.filter((p) => p.id !== product.id).slice(0, 4));
      const updated = [product, ...parsed.filter((p) => p.id !== product.id)].slice(0, 8);
      localStorage.setItem(RECENT_KEY, JSON.stringify(updated));
    } catch {
      // ignore storage errors
    }
  }, [product]);

  // Fetch reviews & eligibility
  const loadReviews = (sort = reviewSort) => {
    catalogService
      .listProductReviews(product.id, sort, 0)
      .then(setReviewsData)
      .catch(() => undefined);
  };

  useEffect(() => {
    loadReviews(reviewSort);
  }, [product.id, reviewSort]);

  useEffect(() => {
    if (!user) {
      setEligibleToReview(false);
      return;
    }
    catalogService
      .checkReviewEligibility(product.id)
      .then((res) => setEligibleToReview(res.eligible))
      .catch(() => setEligibleToReview(false));
  }, [user, product.id]);

  // Variant-aware media list (prioritize variant media first when selected, else full gallery)
  const galleryMedia: ProductMediaDto[] = useMemo(() => {
    if (!product.media.length) return [];
    if (!selectedVariant) return product.media;
    const variantSpecific = product.media.filter((m) => m.variantId === selectedVariant.id);
    if (variantSpecific.length > 0) {
      const rest = product.media.filter((m) => m.variantId !== selectedVariant.id);
      return [...variantSpecific, ...rest];
    }
    return product.media;
  }, [product.media, selectedVariant]);

  const currentMedia = galleryMedia[activeIndex] || galleryMedia[0];
  const displayPrice = selectedVariant ? selectedVariant.effectivePrice : product.effectivePrice;
  const displayRegular = selectedVariant ? selectedVariant.regularPrice : product.regularPrice;
  const displayStock = selectedVariant ? selectedVariant.stockQuantity : product.stockQuantity;
  const displaySku = selectedVariant ? selectedVariant.sku : product.sku;

  const specs = useMemo(() => {
    if (!product.specificationsJson) return null;
    try {
      return JSON.parse(product.specificationsJson) as Record<string, string>;
    } catch {
      return null;
    }
  }, [product.specificationsJson]);

  const handleAddToBag = async () => {
    await addToCart(product.id, selectedVariant?.id ?? null, qty);
  };

  const handleBuyNow = () => {
    const params = new URLSearchParams({
      buyNowProductId: String(product.id),
      qty: String(qty),
    });
    if (selectedVariant) params.set("buyNowVariantId", String(selectedVariant.id));
    router.push(`/checkout?${params.toString()}`);
  };

  const handleWishlist = async () => {
    if (!user) {
      router.push("/login");
      return;
    }
    try {
      if (wishlisted) {
        await accountService.removeFromWishlist(product.id);
        setWishlisted(false);
        notify("Removed from wishlist", "info");
      } else {
        await accountService.addToWishlist(product.id);
        setWishlisted(true);
        notify("Saved to wishlist");
      }
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const onSubmitReview = handleSubmit(async (values) => {
    try {
      await catalogService.submitReview(product.id, values, reviewImages);
      notify("Thank you! Your verified review has been published.");
      reset();
      setReviewImages([]);
      setEligibleToReview(false);
      loadReviews(reviewSort);
    } catch (err) {
      notify(extractErrorMessage(err, "Unable to submit review"), "error");
    }
  });

  const handleMouseMove = (e: React.MouseEvent<HTMLDivElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const x = ((e.clientX - rect.left) / rect.width) * 100;
    const y = ((e.clientY - rect.top) / rect.height) * 100;
    setZoomOrigin(`${x.toFixed(1)}% ${y.toFixed(1)}%`);
  };

  return (
    <div className="mx-auto max-w-7xl px-3 pb-24 pt-5 sm:px-6 sm:pt-6 lg:px-8 lg:pb-14">
      {/* Breadcrumb */}
      <nav aria-label="Breadcrumb" className="mb-6 flex flex-wrap items-center gap-2 text-xs text-ink-muted sm:text-sm">
        <Link href="/" className="hover:text-ink">Home</Link>
        <span>/</span>
        <Link href={`/category/${product.categorySlug}`} className="hover:text-ink">{product.categoryName}</Link>
        <span>/</span>
        <span className="truncate font-medium text-ink">{product.name}</span>
      </nav>

      {/* Main Product Grid */}
      <div className="grid gap-8 lg:grid-cols-12">
        {/* Left: Responsive Gallery (Images + Video + Zoom + Lightbox) */}
        <div className="min-w-0 lg:col-span-7">
          <div className="relative overflow-hidden rounded-2xl border border-surface-border bg-white">
            {currentMedia ? (
              currentMedia.mediaType === "VIDEO" ? (
                <video
                  key={currentMedia.id}
                  src={currentMedia.publicUrl}
                  controls
                  playsInline
                  className="aspect-square w-full bg-black object-contain sm:aspect-[4/3]"
                />
              ) : (
                <div
                  className="relative aspect-square w-full cursor-zoom-in overflow-hidden bg-white sm:aspect-[4/3]"
                  onMouseEnter={() => setZoomActive(true)}
                  onMouseLeave={() => setZoomActive(false)}
                  onMouseMove={handleMouseMove}
                  onClick={() => setLightboxOpen(true)}
                >
                  <img
                    src={currentMedia.publicUrl}
                    alt={currentMedia.altText || product.name}
                    style={{
                      transformOrigin: zoomOrigin,
                      transform: zoomActive ? "scale(1.65)" : "scale(1)",
                    }}
                    className="h-full w-full bg-white object-contain transition-transform duration-200"
                  />
                </div>
              )
            ) : (
              <div className="flex aspect-square items-center justify-center bg-brand-50 sm:aspect-[4/3]">
                <span className="font-serif text-xl text-brand-900">{product.name}</span>
              </div>
            )}

            {galleryMedia.length > 1 && (
              <>
                <button
                  type="button"
                  onClick={() => setActiveIndex((i) => (i - 1 + galleryMedia.length) % galleryMedia.length)}
                  className="absolute left-3 top-1/2 -translate-y-1/2 rounded-full bg-white/90 p-2 text-ink shadow hover:bg-white"
                  aria-label="Previous media"
                >
                  <ChevronLeft className="h-5 w-5" />
                </button>
                <button
                  type="button"
                  onClick={() => setActiveIndex((i) => (i + 1) % galleryMedia.length)}
                  className="absolute right-3 top-1/2 -translate-y-1/2 rounded-full bg-white/90 p-2 text-ink shadow hover:bg-white"
                  aria-label="Next media"
                >
                  <ChevronRight className="h-5 w-5" />
                </button>
              </>
            )}

            {currentMedia && currentMedia.mediaType === "IMAGE" && (
              <button
                type="button"
                onClick={() => setLightboxOpen(true)}
                className="absolute bottom-3 right-3 inline-flex items-center gap-1.5 rounded-lg bg-white/90 px-3 py-1.5 text-xs font-medium text-ink shadow backdrop-blur hover:bg-white"
              >
                <Expand className="h-3.5 w-3.5" /> Fullscreen
              </button>
            )}
          </div>

          {/* Thumbnails */}
          {galleryMedia.length > 1 && (
            <div className="no-scrollbar mt-3 flex gap-2.5 overflow-x-auto pb-1">
              {galleryMedia.map((m, idx) => (
                <button
                  key={m.id}
                  type="button"
                  onClick={() => setActiveIndex(idx)}
                  className={`relative h-16 w-16 shrink-0 overflow-hidden rounded-xl border-2 transition sm:h-20 sm:w-20 ${
                    idx === activeIndex ? "border-ink" : "border-transparent opacity-70 hover:opacity-100"
                  }`}
                >
                  {m.mediaType === "VIDEO" ? (
                    <div className="flex h-full w-full items-center justify-center bg-ink text-white">
                      <Play className="h-5 w-5" />
                    </div>
                  ) : (
                    <img
                      src={m.thumbnailUrl || m.publicUrl}
                      alt={m.altText || product.name}
                      className="h-full w-full bg-white object-contain"
                    />
                  )}
                </button>
              ))}
            </div>
          )}
        </div>

        {/* Right: Details, Variants, Buy Actions */}
        <div className="lg:col-span-5">
          <div className="flex flex-wrap items-center gap-2">
            {product.brand && <Badge tone="neutral">{product.brand}</Badge>}
            {product.isBestseller && <Badge tone="brand">Bestseller</Badge>}
            {product.discountPercentage > 0 && <Badge tone="danger">Save {product.discountPercentage}%</Badge>}
          </div>

          <h1 className="mt-3 font-serif text-2xl font-bold text-ink sm:text-3xl">{product.name}</h1>
          <p className="mt-1 text-xs text-ink-subtle">SKU: {displaySku}</p>

          <div className="mt-3 flex items-center gap-2">
            <div className="flex items-center gap-1 text-amber-400">
              {Array.from({ length: 5 }).map((_, i) => (
                <Star
                  key={i}
                  className={`h-4 w-4 ${
                    i < Math.round(Number(reviewsData?.averageRating ?? product.averageRating))
                      ? "fill-current"
                      : "text-neutral-300"
                  }`}
                />
              ))}
            </div>
            <span className="text-sm font-semibold text-ink">
              {Number(reviewsData?.averageRating ?? product.averageRating).toFixed(1)}
            </span>
            <a href="#reviews" className="text-sm text-ink-muted hover:underline">
              ({reviewsData?.totalReviews ?? product.reviewCount} verified reviews)
            </a>
          </div>

          {/* Pricing */}
          <div className="mt-5 flex items-baseline gap-3">
            <span className="text-2xl font-bold text-ink sm:text-3xl">{formatCurrency(displayPrice)}</span>
            {displayPrice < displayRegular && (
              <span className="text-base text-ink-subtle line-through">{formatCurrency(displayRegular)}</span>
            )}
          </div>
          <p className="mt-1 text-xs text-ink-muted">Inclusive of applicable taxes. Prepaid online checkout only.</p>

          {product.shortDescription && (
            <p className="mt-4 text-sm leading-relaxed text-ink-muted">{product.shortDescription}</p>
          )}

          {/* Variants */}
          {product.variants.length > 0 && (
            <div className="mt-6">
              <p className="text-xs font-semibold uppercase tracking-wider text-ink-subtle">
                Select Option: <span className="text-ink">{selectedVariant?.variantName}</span>
              </p>
              <div className="mt-2.5 flex flex-wrap gap-2">
                {product.variants.map((v) => (
                  <button
                    key={v.id}
                    type="button"
                    disabled={!v.active}
                    onClick={() => {
                      setSelectedVariant(v);
                      setActiveIndex(0);
                    }}
                    className={`min-h-[40px] rounded-xl border px-3.5 py-2 text-sm font-medium transition ${
                      selectedVariant?.id === v.id
                        ? "border-ink bg-ink text-white"
                        : "border-surface-border bg-white text-ink hover:border-ink"
                    } disabled:opacity-40`}
                  >
                    {v.variantName}
                  </button>
                ))}
              </div>
            </div>
          )}

          {/* Stock & Quantity */}
          <div className="mt-6 flex flex-wrap items-center gap-4">
            <div className="inline-flex items-center rounded-xl border border-surface-border bg-white">
              <button
                type="button"
                onClick={() => setQty((q) => Math.max(1, q - 1))}
                className="h-11 w-11 text-lg font-medium hover:bg-surface-muted"
                aria-label="Decrease quantity"
              >
                -
              </button>
              <span className="w-10 text-center text-sm font-semibold">{qty}</span>
              <button
                type="button"
                onClick={() => setQty((q) => Math.min(Math.max(1, displayStock), q + 1))}
                className="h-11 w-11 text-lg font-medium hover:bg-surface-muted"
                aria-label="Increase quantity"
              >
                +
              </button>
            </div>

            <span className={`text-sm font-medium ${displayStock > 0 ? "text-emerald-700" : "text-rose-600"}`}>
              {displayStock > 5
                ? "In Stock — Ready to Ship"
                : displayStock > 0
                ? `Only ${displayStock} left in stock`
                : "Currently Out of Stock"}
            </span>
          </div>

          {/* Primary Actions */}
          <div className="mt-6 flex flex-col gap-3 sm:flex-row">
            <Button
              size="lg"
              disabled={displayStock <= 0}
              onClick={handleAddToBag}
              className="flex-1"
            >
              <ShoppingBag className="h-4 w-4" />
              Add to Bag
            </Button>
            <Button
              size="lg"
              variant="secondary"
              disabled={displayStock <= 0}
              onClick={handleBuyNow}
              className="flex-1"
            >
              <Zap className="h-4 w-4" />
              Buy Now (Prepaid)
            </Button>
            <Button
              size="lg"
              variant="outline"
              onClick={handleWishlist}
              aria-label="Save to wishlist"
              className="sm:w-12 sm:px-0"
            >
              <Heart className={`h-5 w-5 ${wishlisted ? "fill-rose-500 text-rose-500" : ""}`} />
            </Button>
          </div>

          <div className="mt-5 flex items-center gap-2 rounded-xl bg-brand-50 p-3.5 text-xs text-brand-950">
            <ShieldCheck className="h-4 w-4 shrink-0 text-brand-700" />
            <span>
              Prepaid payments exclusively via UPI, Credit/Debit Cards &amp; NetBanking. Cash on Delivery is not offered.
            </span>
          </div>

          {/* Description & Specs */}
          {product.description && (
            <div className="mt-8 border-t border-surface-border pt-6">
              <h2 className="text-sm font-semibold uppercase tracking-wider text-ink-subtle">Description</h2>
              <p className="mt-2 whitespace-pre-line text-sm leading-relaxed text-ink-muted">
                {product.description}
              </p>
            </div>
          )}

          {specs && (
            <div className="mt-6 border-t border-surface-border pt-6">
              <h2 className="text-sm font-semibold uppercase tracking-wider text-ink-subtle">Specifications</h2>
              <dl className="mt-3 divide-y divide-surface-border rounded-xl border border-surface-border bg-white">
                {Object.entries(specs).map(([k, v]) => (
                  <div key={k} className="grid grid-cols-2 gap-4 px-4 py-2.5 text-sm">
                    <dt className="font-medium text-ink-muted">{k}</dt>
                    <dd className="text-right font-medium text-ink">{String(v)}</dd>
                  </div>
                ))}
              </dl>
            </div>
          )}
        </div>
      </div>

      {/* Reviews Section */}
      <section id="reviews" className="mt-14 border-t border-surface-border pt-10">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="font-serif text-2xl font-bold text-ink">Customer Reviews</h2>
            <p className="mt-1 text-sm text-ink-muted">
              Only verified prepaid purchasers can leave a review.
            </p>
          </div>
          <select
            value={reviewSort}
            onChange={(e) => setReviewSort(e.target.value)}
            className="h-10 rounded-lg border border-surface-border bg-white px-3 text-sm"
            aria-label="Sort reviews"
          >
            <option value="newest">Most Recent</option>
            <option value="highest">Highest Rating</option>
            <option value="lowest">Lowest Rating</option>
          </select>
        </div>

        <div className="mt-6 grid gap-8 lg:grid-cols-12">
          {/* Distribution + Review Form */}
          <div className="space-y-6 lg:col-span-4">
            {reviewsData && (
              <div className="rounded-2xl border border-surface-border bg-white p-5">
                <div className="flex items-baseline gap-2">
                  <span className="text-3xl font-bold text-ink">
                    {Number(reviewsData.averageRating).toFixed(1)}
                  </span>
                  <span className="text-sm text-ink-muted">out of 5 ({reviewsData.totalReviews} reviews)</span>
                </div>
                <div className="mt-4 space-y-2">
                  {[5, 4, 3, 2, 1].map((star) => {
                    const count = reviewsData.ratingDistribution?.[star] ?? 0;
                    const pct = reviewsData.totalReviews ? Math.round((count / reviewsData.totalReviews) * 100) : 0;
                    return (
                      <div key={star} className="flex items-center gap-2 text-xs">
                        <span className="w-6 font-medium">{star}★</span>
                        <div className="h-2 flex-1 overflow-hidden rounded-full bg-surface-muted">
                          <div className="h-full bg-amber-400" style={{ width: `${pct}%` }} />
                        </div>
                        <span className="w-8 text-right text-ink-subtle">{count}</span>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {eligibleToReview && (
              <form onSubmit={onSubmitReview} className="space-y-4 rounded-2xl border border-surface-border bg-white p-5">
                <h3 className="text-base font-semibold text-ink">Write a Verified Review</h3>
                <div>
                  <label className="text-xs font-medium text-ink-muted">Rating</label>
                  <select
                    {...register("rating")}
                    className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
                  >
                    <option value={5}>5 Stars — Excellent</option>
                    <option value={4}>4 Stars — Very Good</option>
                    <option value={3}>3 Stars — Good</option>
                    <option value={2}>2 Stars — Fair</option>
                    <option value={1}>1 Star — Poor</option>
                  </select>
                </div>
                <div>
                  <label className="text-xs font-medium text-ink-muted">Review Title</label>
                  <input
                    {...register("title")}
                    placeholder="Summarize your experience"
                    className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
                  />
                  {errors.title && <p className="mt-1 text-xs text-rose-600">{errors.title.message}</p>}
                </div>
                <div>
                  <label className="text-xs font-medium text-ink-muted">Your Review</label>
                  <textarea
                    {...register("comment")}
                    rows={3}
                    placeholder="Share build quality, sizing, or delivery impressions..."
                    className="mt-1 w-full rounded-lg border border-surface-border p-3 text-sm"
                  />
                  {errors.comment && <p className="mt-1 text-xs text-rose-600">{errors.comment.message}</p>}
                </div>
                <div>
                  <label className="text-xs font-medium text-ink-muted">Photos (optional, max 5)</label>
                  <input
                    type="file"
                    multiple
                    accept="image/jpeg,image/png,image/webp"
                    onChange={(e) => setReviewImages(Array.from(e.target.files || []).slice(0, 5))}
                    className="mt-1 block w-full text-xs text-ink-muted"
                  />
                </div>
                <Button type="submit" loading={isSubmitting} className="w-full">
                  Submit Verified Review
                </Button>
              </form>
            )}
          </div>

          {/* Review List */}
          <div className="space-y-4 lg:col-span-8">
            {!reviewsData || reviewsData.reviews.items.length === 0 ? (
              <div className="rounded-2xl border border-dashed border-surface-border p-8 text-center text-sm text-ink-muted">
                No reviews yet for this product.
              </div>
            ) : (
              reviewsData.reviews.items.map((r) => (
                <article key={r.id} className="rounded-2xl border border-surface-border bg-white p-5">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <span className="text-sm font-semibold text-ink">{r.authorName}</span>
                      {r.verifiedPurchase && (
                        <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-2 py-0.5 text-[11px] font-semibold text-emerald-700">
                          <CheckCircle2 className="h-3 w-3" /> Verified Purchase
                        </span>
                      )}
                    </div>
                    <span className="text-xs text-ink-subtle">{formatDate(r.createdAt)}</span>
                  </div>

                  <div className="mt-2 flex items-center gap-1 text-amber-400">
                    {Array.from({ length: r.rating }).map((_, idx) => (
                      <Star key={idx} className="h-4 w-4 fill-current" />
                    ))}
                  </div>
                  <h4 className="mt-2 text-sm font-semibold text-ink">{r.title}</h4>
                  <p className="mt-1 text-sm leading-relaxed text-ink-muted">{r.comment}</p>

                  {r.imageUrls.length > 0 && (
                    <div className="mt-3 flex flex-wrap gap-2">
                      {r.imageUrls.map((url, idx) => (
                        <img
                          key={idx}
                          src={url}
                          alt="Customer review photo"
                          className="h-16 w-16 rounded-lg border border-surface-border bg-white object-contain"
                        />
                      ))}
                    </div>
                  )}

                  {r.adminReply && (
                    <div className="mt-3 rounded-xl bg-surface-muted p-3 text-xs">
                      <p className="font-semibold text-ink">Response from Hindustan Goods:</p>
                      <p className="mt-1 text-ink-muted">{r.adminReply}</p>
                    </div>
                  )}

                  <div className="mt-3 flex justify-end">
                    <button
                      type="button"
                      onClick={() =>
                        catalogService
                          .reportReview(r.id, "Reported by shopper")
                          .then(() => notify("Review flagged for moderation", "info"))
                      }
                      className="inline-flex items-center gap-1 text-xs text-ink-subtle hover:text-rose-600"
                    >
                      <Flag className="h-3 w-3" /> Report
                    </button>
                  </div>
                </article>
              ))
            )}
          </div>
        </div>
      </section>

      {/* Related Products */}
      {product.relatedProducts.length > 0 && (
        <section className="mt-14 border-t border-surface-border pt-10">
          <h2 className="font-serif text-2xl font-bold text-ink">Related Products</h2>
          <div className="mt-6 grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-4">
            {product.relatedProducts.map((p) => (
              <ProductCard key={p.id} product={p} />
            ))}
          </div>
        </section>
      )}

      {/* Recently Viewed */}
      {recentlyViewed.length > 0 && (
        <section className="mt-12 border-t border-surface-border pt-10">
          <h2 className="font-serif text-xl font-bold text-ink">Recently Viewed</h2>
          <div className="mt-5 grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-4">
            {recentlyViewed.map((p) => (
              <ProductCard key={p.id} product={p} />
            ))}
          </div>
        </section>
      )}

      {/* Sticky Mobile Action Bar */}
      <div className="fixed inset-x-0 bottom-0 z-30 flex items-center gap-2 border-t border-surface-border bg-white/95 px-4 py-2.5 backdrop-blur lg:hidden">
        <div className="min-w-0 flex-1">
          <p className="truncate text-xs font-medium text-ink-muted">{product.name}</p>
          <p className="text-sm font-bold text-ink">{formatCurrency(displayPrice)}</p>
        </div>
        <Button size="sm" disabled={displayStock <= 0} onClick={handleAddToBag}>
          Add to Bag
        </Button>
        <Button size="sm" variant="secondary" disabled={displayStock <= 0} onClick={handleBuyNow}>
          Buy Now
        </Button>
      </div>

      {/* Fullscreen Lightbox */}
      {lightboxOpen && currentMedia && currentMedia.mediaType === "IMAGE" && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/90 p-4"
          role="dialog"
          aria-modal="true"
        >
          <button
            type="button"
            onClick={() => setLightboxOpen(false)}
            className="absolute right-4 top-4 rounded-full bg-white/15 p-2 text-white hover:bg-white/25"
            aria-label="Close fullscreen viewer"
          >
            <X className="h-6 w-6" />
          </button>
          <img
            src={currentMedia.publicUrl}
            alt={currentMedia.altText || product.name}
            className="max-h-[90vh] max-w-[95vw] rounded-xl object-contain"
          />
        </div>
      )}
    </div>
  );
}
