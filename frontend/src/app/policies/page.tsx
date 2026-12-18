import React from "react";
import type { Metadata } from "next";

export const metadata: Metadata = {
  title: "Store Policies",
  description: "Shipping, prepaid payments, returns, and privacy policies.",
};

export default function PoliciesPage() {
  return (
    <div className="mx-auto max-w-4xl space-y-8 px-4 py-12 sm:px-6 lg:px-8">
      <h1 className="font-serif text-3xl font-bold text-ink">Store Policies</h1>

      <section className="rounded-2xl border border-surface-border bg-white p-6">
        <h2 className="text-lg font-semibold text-ink">Prepaid-Only Payment Policy</h2>
        <p className="mt-2 text-sm leading-relaxed text-ink-muted">
          All orders are strictly prepaid using Razorpay (UPI, Credit Cards, Debit Cards, NetBanking). Cash on Delivery is not supported. Inventory is reserved only while payment is completed and verified server-side.
        </p>
      </section>

      <section className="rounded-2xl border border-surface-border bg-white p-6">
        <h2 className="text-lg font-semibold text-ink">Shipping &amp; Dispatch</h2>
        <p className="mt-2 text-sm leading-relaxed text-ink-muted">
          Confirmed prepaid orders ship within 24–48 business hours with courier tracking details sent via email and visible in your account dashboard.
        </p>
      </section>

      <section className="rounded-2xl border border-surface-border bg-white p-6">
        <h2 className="text-lg font-semibold text-ink">Returns &amp; Refunds</h2>
        <p className="mt-2 text-sm leading-relaxed text-ink-muted">
          Delivered items may be requested for return within 7 days. Approved refunds are processed back to your original prepaid payment source via Razorpay within 5–7 business days.
        </p>
      </section>
    </div>
  );
}
