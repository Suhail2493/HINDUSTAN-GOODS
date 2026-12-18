import React from "react";
import type { Metadata } from "next";
import { ExternalLink, Mail, MapPin, Phone } from "lucide-react";
import { ContactForm } from "@/components/store/ContactForm";

export const metadata: Metadata = {
  title: "Contact Us",
  description: "Get in touch with Hindustan Goods customer support.",
};

export default function ContactPage() {
  return (
    <div className="mx-auto max-w-5xl space-y-10 px-4 py-12 sm:px-6 lg:px-8">
      <div>
        <h1 className="font-serif text-3xl font-bold text-ink">Contact Us</h1>
        <p className="mt-2 text-sm text-ink-muted">
          Need help with an order, shipment tracking, or return? Reach our team anytime.
        </p>
      </div>

      <div className="grid gap-5 sm:grid-cols-3">
        <a
          href="mailto:support@hindustangoods.com"
          className="rounded-2xl border border-surface-border bg-white p-5 transition hover:border-brand-300 hover:shadow-soft"
        >
          <Mail className="h-5 w-5 text-brand-600" />
          <h2 className="mt-3 text-sm font-semibold text-ink">Email Support</h2>
          <p className="mt-1 text-sm text-brand-700 underline-offset-2 hover:underline">
            support@hindustangoods.com
          </p>
        </a>

        <a
          href="tel:+919876543210"
          className="rounded-2xl border border-surface-border bg-white p-5 transition hover:border-brand-300 hover:shadow-soft"
        >
          <Phone className="h-5 w-5 text-brand-600" />
          <h2 className="mt-3 text-sm font-semibold text-ink">Phone</h2>
          <p className="mt-1 text-sm text-brand-700 underline-offset-2 hover:underline">
            +91 98765 43210
          </p>
        </a>

        <div className="rounded-2xl border border-surface-border bg-white p-5">
          <MapPin className="h-5 w-5 text-brand-600" />
          <h2 className="mt-3 text-sm font-semibold text-ink">Studio Address</h2>
          <p className="mt-1 text-sm text-ink-muted">42 Residency Road, Bengaluru 560025</p>
        </div>
      </div>

      <ContactForm />

      <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-surface-border bg-surface-muted p-5 text-sm">
        <div>
          <p className="font-semibold text-ink">Connect with Hindustan Goods</p>
          <p className="text-xs text-ink-muted">Follow product drops, craft stories, and announcements.</p>
        </div>
        <div className="flex flex-wrap gap-3">
          <a
            href="https://instagram.com/hindustangoods"
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1.5 rounded-xl border border-surface-border bg-white px-4 py-2 text-xs font-semibold text-ink hover:bg-brand-50"
          >
            Instagram <ExternalLink className="h-3.5 w-3.5" />
          </a>
          <a
            href="https://x.com/hindustangoods"
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-1.5 rounded-xl border border-surface-border bg-white px-4 py-2 text-xs font-semibold text-ink hover:bg-brand-50"
          >
            X (Twitter) <ExternalLink className="h-3.5 w-3.5" />
          </a>
        </div>
      </div>
    </div>
  );
}
