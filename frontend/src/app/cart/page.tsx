"use client";

import React, { useState } from "react";
import Link from "next/link";
import { Minus, Plus, ShieldCheck, ShoppingBag, Tag, Trash2 } from "lucide-react";
import { useCart } from "@/contexts/CartContext";
import { formatCurrency } from "@/lib/format";
import { Button, EmptyState } from "@/components/common/ui";

export default function CartPage() {
  const { cart, loading, updateQuantity, removeItem, applyCoupon } = useCart();
  const [couponInput, setCouponInput] = useState("");
  const [applying, setApplying] = useState(false);

  const handleCoupon = async (e: React.FormEvent) => {
    e.preventDefault();
    setApplying(true);
    try {
      await applyCoupon(couponInput.trim());
    } finally {
      setApplying(false);
    }
  };

  if (!loading && (!cart || cart.items.length === 0)) {
    return (
      <div className="mx-auto max-w-4xl px-4 py-14 sm:px-6">
        <EmptyState
          icon={<ShoppingBag className="h-10 w-10" />}
          title="Your shopping bag is empty"
          description="Explore our collection and add your favorite essentials to proceed with secure prepaid checkout."
          action={
            <Link href="/products">
              <Button>Browse Products</Button>
            </Link>
          }
        />
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-3 py-6 sm:px-6 sm:py-8 lg:px-8">
      <h1 className="font-serif text-2xl font-bold text-ink sm:text-3xl">Shopping Bag</h1>

      <div className="mt-5 grid gap-6 sm:mt-6 sm:gap-8 lg:grid-cols-12">
        {/* Line Items */}
        <div className="min-w-0 space-y-4 lg:col-span-8">
          {cart?.items.map((item) => (
            <div
              key={item.id}
              className="flex flex-col gap-4 rounded-2xl border border-surface-border bg-white p-4 sm:flex-row sm:items-center"
            >
              <Link
                href={`/products/${item.productSlug}`}
                className="h-24 w-24 shrink-0 overflow-hidden rounded-xl border border-surface-border bg-white"
              >
                {item.thumbnailUrl ? (
                  <img
                    src={item.thumbnailUrl}
                    alt={item.productName}
                    className="h-full w-full bg-white object-contain"
                  />
                ) : (
                  <div className="flex h-full w-full items-center justify-center text-xs text-ink-subtle">
                    No Image
                  </div>
                )}
              </Link>

              <div className="min-w-0 flex-1">
                <Link
                  href={`/products/${item.productSlug}`}
                  className="line-clamp-2 text-sm font-semibold text-ink hover:underline sm:text-base"
                >
                  {item.productName}
                </Link>
                <p className="mt-0.5 text-xs text-ink-subtle">
                  SKU: {item.sku}
                  {item.variantName ? ` • ${item.variantName}` : ""}
                </p>
                <div className="mt-2 flex items-baseline gap-2">
                  <span className="text-sm font-bold text-ink">
                    {formatCurrency(item.unitSalePrice)}
                  </span>
                  {item.unitSalePrice < item.unitRegularPrice && (
                    <span className="text-xs text-ink-subtle line-through">
                      {formatCurrency(item.unitRegularPrice)}
                    </span>
                  )}
                </div>
              </div>

              <div className="flex items-center justify-between gap-4 sm:justify-end">
                <div className="inline-flex items-center rounded-lg border border-surface-border">
                  <button
                    type="button"
                    onClick={() => updateQuantity(item.id, item.quantity - 1)}
                    className="flex h-9 w-9 items-center justify-center hover:bg-surface-muted"
                    aria-label="Decrease quantity"
                  >
                    <Minus className="h-3.5 w-3.5" />
                  </button>
                  <span className="w-8 text-center text-sm font-semibold">{item.quantity}</span>
                  <button
                    type="button"
                    disabled={item.quantity >= item.availableStock}
                    onClick={() => updateQuantity(item.id, item.quantity + 1)}
                    className="flex h-9 w-9 items-center justify-center hover:bg-surface-muted disabled:opacity-40"
                    aria-label="Increase quantity"
                  >
                    <Plus className="h-3.5 w-3.5" />
                  </button>
                </div>

                <div className="text-right">
                  <p className="text-sm font-bold text-ink">{formatCurrency(item.lineTotal)}</p>
                  <button
                    type="button"
                    onClick={() => removeItem(item.id)}
                    className="mt-1 inline-flex items-center gap-1 text-xs text-rose-600 hover:underline"
                  >
                    <Trash2 className="h-3.5 w-3.5" /> Remove
                  </button>
                </div>
              </div>
            </div>
          ))}
        </div>

        {/* Summary */}
        {cart && (
          <aside className="h-fit rounded-2xl border border-surface-border bg-white p-5 lg:col-span-4">
            <h2 className="font-serif text-lg font-bold text-ink">Order Summary</h2>

            <form onSubmit={handleCoupon} className="mt-4 flex gap-2">
              <div className="relative flex-1">
                <Tag className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-subtle" />
                <input
                  type="text"
                  value={couponInput}
                  onChange={(e) => setCouponInput(e.target.value)}
                  placeholder={cart.appliedCouponCode || "Coupon code"}
                  className="h-10 w-full rounded-lg border border-surface-border pl-9 pr-3 text-sm uppercase"
                  aria-label="Coupon code"
                />
              </div>
              <Button type="submit" variant="outline" size="sm" loading={applying}>
                Apply
              </Button>
            </form>
            {cart.appliedCouponCode && (
              <div className="mt-2 flex items-center justify-between text-xs text-emerald-700">
                <span>Applied: {cart.appliedCouponCode}</span>
                <button type="button" onClick={() => applyCoupon("")} className="underline">
                  Remove
                </button>
              </div>
            )}

            <dl className="mt-5 space-y-2.5 border-t border-surface-border pt-4 text-sm">
              <div className="flex justify-between">
                <dt className="text-ink-muted">Subtotal ({cart.totalItems} items)</dt>
                <dd className="font-medium text-ink">{formatCurrency(cart.regularSubtotal)}</dd>
              </div>
              {cart.productDiscount > 0 && (
                <div className="flex justify-between text-emerald-700">
                  <dt>Product Savings</dt>
                  <dd>-{formatCurrency(cart.productDiscount)}</dd>
                </div>
              )}
              {cart.couponDiscount > 0 && (
                <div className="flex justify-between text-emerald-700">
                  <dt>Coupon ({cart.appliedCouponCode})</dt>
                  <dd>-{formatCurrency(cart.couponDiscount)}</dd>
                </div>
              )}
              <div className="flex justify-between">
                <dt className="text-ink-muted">Delivery</dt>
                <dd className="font-medium text-ink">
                  {cart.shippingAmount === 0 ? "FREE" : formatCurrency(cart.shippingAmount)}
                </dd>
              </div>
              <div className="flex justify-between border-t border-surface-border pt-3 text-base font-bold text-ink">
                <dt>Payable Amount</dt>
                <dd>{formatCurrency(cart.totalPayable)}</dd>
              </div>
            </dl>

            <Link href="/checkout" className="mt-5 block">
              <Button size="lg" className="w-full">
                Proceed to Prepaid Checkout
              </Button>
            </Link>

            <p className="mt-3 flex items-center justify-center gap-1.5 text-center text-xs text-ink-muted">
              <ShieldCheck className="h-4 w-4 text-brand-600" />
              Prepaid only via UPI, Cards &amp; NetBanking
            </p>
          </aside>
        )}
      </div>
    </div>
  );
}
