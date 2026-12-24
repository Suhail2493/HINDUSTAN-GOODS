"use client";

import React, { useState } from "react";
import Link from "next/link";
import { ShieldCheck } from "lucide-react";
import { catalogService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Button } from "@/components/common/ui";

export function Footer() {
  const { notify } = useToast();
  const [email, setEmail] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const handleSubscribe = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email.trim()) return;
    setSubmitting(true);
    try {
      await catalogService.subscribeNewsletter(email.trim());
      notify("Subscribed to Hindustan Goods updates!");
      setEmail("");
    } catch (err) {
      notify(extractErrorMessage(err, "Unable to subscribe"), "error");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <footer className="border-t border-surface-border bg-ink text-white">
      <div className="mx-auto max-w-7xl px-3 py-10 sm:px-6 sm:py-12 lg:px-8">
        <div className="grid gap-10 md:grid-cols-2 lg:grid-cols-4">
          <div>
            <h3 className="font-serif text-xl font-bold">Hindustan Goods</h3>
            <p className="mt-3 text-sm leading-relaxed text-neutral-300">
              Thoughtfully crafted physical goods built for everyday longevity. Protected by 100% verified prepaid checkout.
            </p>
            <div className="mt-4 inline-flex items-center gap-2 rounded-lg border border-white/15 bg-white/5 px-3 py-1.5 text-xs text-neutral-200">
              <ShieldCheck className="h-4 w-4 text-brand-400" />
              Prepaid Only &bull; Razorpay Secured
            </div>
            <div className="mt-4 flex flex-wrap gap-3 text-xs text-neutral-300">
              <a
                href="https://instagram.com/hindustangoods"
                target="_blank"
                rel="noopener noreferrer"
                className="hover:text-white hover:underline"
              >
                Instagram
              </a>
              <span>&bull;</span>
              <a
                href="https://x.com/hindustangoods"
                target="_blank"
                rel="noopener noreferrer"
                className="hover:text-white hover:underline"
              >
                X (Twitter)
              </a>
              <span>&bull;</span>
              <a href="mailto:support@hindustangoods.com" className="hover:text-white hover:underline">
                support@hindustangoods.com
              </a>
            </div>
          </div>

          <div>
            <h4 className="text-xs font-semibold uppercase tracking-wider text-neutral-400">Shop</h4>
            <ul className="mt-4 space-y-2.5 text-sm text-neutral-300">
              <li><Link href="/products" className="hover:text-white">All Products</Link></li>
              <li><Link href="/products?trending=true" className="hover:text-white">Trending Now</Link></li>
              <li><Link href="/products?bestseller=true" className="hover:text-white">Best Sellers</Link></li>
              <li><Link href="/products?discounted=true" className="hover:text-white">Special Offers</Link></li>
            </ul>
          </div>

          <div>
            <h4 className="text-xs font-semibold uppercase tracking-wider text-neutral-400">Customer Care</h4>
            <ul className="mt-4 space-y-2.5 text-sm text-neutral-300">
              <li><Link href="/about" className="hover:text-white">About the Founder</Link></li>
              <li><Link href="/account/orders" className="hover:text-white">Track My Order</Link></li>
              <li><Link href="/account/returns" className="hover:text-white">Returns &amp; Refunds</Link></li>
              <li><Link href="/contact" className="hover:text-white">Contact Us</Link></li>
              <li><Link href="/policies" className="hover:text-white">Shipping &amp; Privacy Policies</Link></li>
            </ul>
          </div>

          <div>
            <h4 className="text-xs font-semibold uppercase tracking-wider text-neutral-400">Newsletter</h4>
            <p className="mt-3 text-sm text-neutral-300">
              Get early access to new releases and seasonal offers.
            </p>
            <form onSubmit={handleSubscribe} className="mt-4 flex flex-col gap-2 sm:flex-row">
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@example.com"
                className="h-11 flex-1 rounded-lg border border-white/20 bg-white/10 px-3 text-sm text-white placeholder:text-neutral-400 focus:border-brand-400 focus:outline-none"
                aria-label="Newsletter email"
              />
              <Button type="submit" variant="secondary" loading={submitting} className="shrink-0">
                Join
              </Button>
            </form>
          </div>
        </div>

        <div className="mt-10 flex flex-col items-start justify-between gap-4 border-t border-white/10 pt-6 text-xs text-neutral-400 sm:flex-row sm:items-center">
          <p>&copy; {new Date().getFullYear()} Hindustan Goods. All rights reserved.</p>
          <p>Accepted Payments: UPI &bull; Credit Cards &bull; Debit Cards &bull; NetBanking (Prepaid Only)</p>
        </div>
      </div>
    </footer>
  );
}
