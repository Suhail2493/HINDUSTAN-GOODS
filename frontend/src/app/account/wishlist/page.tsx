"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { Heart } from "lucide-react";
import { accountService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import type { ProductSummaryDto } from "@/types";
import { Button, EmptyState } from "@/components/common/ui";
import { ProductCard } from "@/components/products/ProductCard";

export default function WishlistPage() {
  const { notify } = useToast();
  const [items, setItems] = useState<ProductSummaryDto[]>([]);
  const [loading, setLoading] = useState(true);

  const load = () => {
    setLoading(true);
    accountService
      .listWishlist()
      .then(setItems)
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    load();
  }, []);

  const handleToggle = async (productId: number) => {
    await accountService.removeFromWishlist(productId);
    notify("Removed from wishlist", "info");
    load();
  };

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">My Wishlist</h1>

      {!loading && items.length === 0 ? (
        <EmptyState
          icon={<Heart className="h-10 w-10" />}
          title="Your wishlist is empty"
          description="Save products you love to revisit them anytime."
          action={<Link href="/products"><Button>Explore Catalog</Button></Link>}
        />
      ) : (
        <div className="grid grid-cols-2 gap-4 md:grid-cols-3">
          {items.map((p) => (
            <ProductCard key={p.id} product={p} wishlisted onWishlistToggle={handleToggle} />
          ))}
        </div>
      )}
    </div>
  );
}
