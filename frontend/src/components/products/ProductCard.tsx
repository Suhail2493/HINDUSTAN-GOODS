"use client";

import React from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { Heart, ShoppingBag, Star } from "lucide-react";
import type { ProductSummaryDto } from "@/types";
import { formatCurrency } from "@/lib/format";
import { extractErrorMessage } from "@/lib/api";
import { useCart } from "@/contexts/CartContext";
import { Badge } from "@/components/common/ui";

export function ProductCard({
  product,
  onWishlistToggle,
  wishlisted = false,
}: {
  product: ProductSummaryDto;
  onWishlistToggle?: (productId: number) => void;
  wishlisted?: boolean;
}) {
  const router = useRouter();
  const { addToCart } = useCart();
  const imgSrc = product.primaryThumbnailUrl || product.primaryImageUrl;

  return (
    <article className="group relative flex flex-col overflow-hidden rounded-2xl border border-surface-border bg-white transition hover:shadow-card">
      <Link href={`/products/${product.slug}`} className="relative block aspect-square w-full overflow-hidden bg-white">
        {imgSrc ? (
          <img
            src={imgSrc}
            alt={product.name}
            loading="lazy"
            className="h-full w-full bg-white object-contain p-1.5 transition duration-300 group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center bg-gradient-to-br from-brand-50 to-brand-100 p-4 text-center">
            <span className="font-serif text-sm font-medium text-brand-900">{product.name}</span>
          </div>
        )}

        <div className="absolute left-2.5 top-2.5 flex flex-wrap gap-1.5">
          {product.discountPercentage > 0 && (
            <Badge tone="danger">-{product.discountPercentage}%</Badge>
          )}
          {product.isBestseller && <Badge tone="brand">Bestseller</Badge>}
          {product.isNewArrival && !product.isBestseller && <Badge tone="neutral">New</Badge>}
        </div>

        {!product.inStock && (
          <div className="absolute inset-x-0 bottom-0 bg-ink/80 py-1 text-center text-xs font-medium text-white">
            Out of Stock
          </div>
        )}
      </Link>

      {onWishlistToggle && (
        <button
          type="button"
          onClick={() => onWishlistToggle(product.id)}
          aria-label="Toggle wishlist"
          className="absolute right-2.5 top-2.5 inline-flex h-9 w-9 items-center justify-center rounded-full bg-white/90 text-ink shadow-sm backdrop-blur transition hover:bg-white"
        >
          <Heart className={`h-4 w-4 ${wishlisted ? "fill-rose-500 text-rose-500" : ""}`} />
        </button>
      )}

      <div className="flex min-w-0 flex-1 flex-col p-2.5 sm:p-4">
        <p className="truncate text-[10px] font-medium uppercase tracking-wider text-ink-subtle sm:text-[11px]">
          {product.categoryName}
        </p>
        <Link
          href={`/products/${product.slug}`}
          className="mt-1 line-clamp-2 text-xs font-semibold text-ink hover:text-brand-700 sm:text-base"
        >
          {product.name}
        </Link>

        <div className="mt-1.5 flex items-center gap-1 text-[11px] text-ink-muted sm:text-xs">
          <Star className="h-3.5 w-3.5 fill-amber-400 text-amber-400" />
          <span className="font-medium text-ink">{Number(product.averageRating || 0).toFixed(1)}</span>
          <span>({product.reviewCount})</span>
        </div>

        <div className="mt-auto flex items-center justify-between gap-1.5 pt-2.5 sm:gap-2 sm:pt-3">
          <div className="flex min-w-0 flex-wrap items-baseline gap-x-1.5 gap-y-0.5">
            <span className="text-xs font-bold text-ink sm:text-base">
              {formatCurrency(product.effectivePrice)}
            </span>
            {product.discountedPrice && product.discountedPrice < product.regularPrice && (
              <span className="text-[10px] text-ink-subtle line-through sm:text-xs">
                {formatCurrency(product.regularPrice)}
              </span>
            )}
          </div>

          <button
            type="button"
            disabled={!product.inStock}
            onClick={() =>
              addToCart(product.id, null, 1).catch((err) => {
                const msg = extractErrorMessage(err, "");
                if (msg.toLowerCase().includes("variant")) {
                  router.push(`/products/${product.slug}`);
                }
              })
            }
            aria-label={`Add ${product.name} to bag`}
            className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg border border-surface-border bg-surface-muted text-ink transition hover:bg-ink hover:text-white disabled:cursor-not-allowed disabled:opacity-40 sm:h-9 sm:w-9"
          >
            <ShoppingBag className="h-4 w-4" />
          </button>
        </div>
      </div>
    </article>
  );
}
