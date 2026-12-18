"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { Star } from "lucide-react";
import { accountService } from "@/services";
import { formatDate } from "@/lib/format";
import type { ReviewDto } from "@/types";
import { EmptyState } from "@/components/common/ui";

export default function MyReviewsPage() {
  const [reviews, setReviews] = useState<ReviewDto[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    accountService
      .listMyReviews(0)
      .then((res) => setReviews(res.items))
      .finally(() => setLoading(false));
  }, []);

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">My Product Reviews</h1>

      {!loading && reviews.length === 0 ? (
        <EmptyState
          icon={<Star className="h-10 w-10" />}
          title="No reviews submitted yet"
          description="After purchasing a product, you can leave a verified buyer review on its product page."
        />
      ) : (
        <div className="space-y-4">
          {reviews.map((r) => (
            <div key={r.id} className="rounded-2xl border border-surface-border bg-white p-5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <Link href={`/products/${r.productSlug}`} className="font-semibold text-ink hover:underline">
                  {r.productName}
                </Link>
                <span className="text-xs text-ink-subtle">{formatDate(r.createdAt)}</span>
              </div>
              <div className="mt-1 flex gap-1 text-amber-400">
                {Array.from({ length: r.rating }).map((_, idx) => (
                  <Star key={idx} className="h-4 w-4 fill-current" />
                ))}
              </div>
              <p className="mt-2 text-sm font-semibold text-ink">{r.title}</p>
              <p className="mt-1 text-sm text-ink-muted">{r.comment}</p>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
