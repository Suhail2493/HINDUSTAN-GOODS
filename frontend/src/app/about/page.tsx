import React from "react";
import Link from "next/link";
import type { Metadata } from "next";
import { Award, HeartHandshake, ShieldCheck, ArrowRight } from "lucide-react";
import { AboutFounderSection } from "@/components/store/AboutFounderSection";

export const metadata: Metadata = {
  title: "About the Founder",
  description:
    "Meet Kamraan, the founder of Hindustan Goods, and learn about our commitment to quality products, fair prices, and a trustworthy shopping experience.",
};

export default function AboutPage() {
  const pillars = [
    {
      icon: Award,
      title: "Carefully Selected Quality",
      description:
        "Every product in our catalog is vetted for material longevity, utility, and everyday craftsmanship.",
    },
    {
      icon: ShieldCheck,
      title: "Fair & Transparent Pricing",
      description:
        "Honest value with secure, verified prepaid checkout and zero hidden surprises at delivery.",
    },
    {
      icon: HeartHandshake,
      title: "Dedicated Support",
      description:
        "Long-term customer relationships backed by responsive support, live tracking, and hassle-free returns.",
    },
  ];

  return (
    <div className="bg-surface">
      <AboutFounderSection asPageHeading />

      <section className="border-t border-surface-border bg-surface-muted py-12">
        <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
          <div className="max-w-2xl">
            <h2 className="font-serif text-2xl font-bold text-ink">What We Stand For</h2>
            <p className="mt-1 text-sm text-ink-muted">
              The principles that guide every product we curate and every order we deliver.
            </p>
          </div>

          <div className="mt-6 grid gap-5 md:grid-cols-3">
            {pillars.map((pillar) => {
              const Icon = pillar.icon;
              return (
                <div
                  key={pillar.title}
                  className="rounded-2xl border border-surface-border bg-white p-6 shadow-sm"
                >
                  <Icon className="h-6 w-6 text-brand-600" />
                  <h3 className="mt-3 text-base font-semibold text-ink">{pillar.title}</h3>
                  <p className="mt-1.5 text-sm leading-relaxed text-ink-muted">
                    {pillar.description}
                  </p>
                </div>
              );
            })}
          </div>

          <div className="mt-8 flex flex-wrap gap-3">
            <Link
              href="/products"
              className="inline-flex min-h-[44px] items-center gap-2 rounded-xl bg-ink px-6 py-3 text-sm font-semibold text-white transition hover:bg-neutral-800"
            >
              Explore Our Collection
              <ArrowRight className="h-4 w-4" />
            </Link>
            <Link
              href="/contact"
              className="inline-flex min-h-[44px] items-center rounded-xl border border-surface-border bg-white px-5 py-3 text-sm font-semibold text-ink transition hover:bg-surface-muted"
            >
              Contact Us
            </Link>
          </div>
        </div>
      </section>
    </div>
  );
}
