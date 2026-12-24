import React from "react";
import Link from "next/link";
import { ArrowRight, Quote, Sparkles } from "lucide-react";

interface AboutFounderSectionProps {
  /** Whether to show a link to the dedicated /about page (useful on the homepage). */
  showAboutLink?: boolean;
  /** Render main page h1 instead of section h2 when used as the primary heading on /about. */
  asPageHeading?: boolean;
}

/**
 * Editorial founder introduction section featuring Kamraan's portrait and message.
 */
export function AboutFounderSection({
  showAboutLink = false,
  asPageHeading = false,
}: AboutFounderSectionProps) {
  const HeadingTag = asPageHeading ? "h1" : "h2";

  return (
    <section
      aria-labelledby="about-founder-heading"
      className="mx-auto max-w-7xl px-3 py-8 sm:px-6 sm:py-12 lg:px-8"
    >
      <div className="overflow-hidden rounded-2xl border border-brand-200/70 bg-gradient-to-br from-brand-50 via-white to-brand-50/40 p-4 shadow-card sm:rounded-3xl sm:p-10 lg:p-12">
        <div className="grid items-center gap-6 sm:gap-8 md:grid-cols-12 lg:gap-12">
          {/* Founder Portrait */}
          <div className="min-w-0 md:col-span-5">
            <div className="relative mx-auto w-full max-w-sm overflow-hidden rounded-2xl border border-brand-200/80 bg-gradient-to-b from-brand-100/70 to-brand-50 p-2 shadow-soft sm:p-3">
              <div className="overflow-hidden rounded-xl bg-white">
                <img
                  src="/images/founder-kamraan.jpg"
                  alt="Kamraan — Founder"
                  className="aspect-[3/4] w-full object-cover object-top"
                />
              </div>
              <div className="mt-3 flex items-center justify-between px-1 pb-1">
                <div>
                  <p className="font-serif text-base font-bold text-ink">Kamraan</p>
                  <p className="text-xs font-medium text-ink-muted">Founder</p>
                </div>
                <span className="inline-flex items-center gap-1 rounded-full bg-brand-200/70 px-2.5 py-1 text-[11px] font-semibold text-brand-950">
                  <Sparkles className="h-3 w-3" />
                  Our Story
                </span>
              </div>
            </div>
          </div>

          {/* Founder Message */}
          <div className="min-w-0 md:col-span-7">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-brand-200/70 px-3 py-1 text-xs font-semibold text-brand-950">
              <Quote className="h-3.5 w-3.5" />
              About the Founder
            </span>

            <HeadingTag
              id="about-founder-heading"
              className="mt-4 font-serif text-2xl font-bold tracking-tight text-ink sm:text-3xl lg:text-4xl"
            >
              Hello, I&apos;m Kamraan!
            </HeadingTag>

            <p className="mt-3 text-base font-semibold text-brand-800">
              Welcome to our store!
            </p>

            <div className="mt-4 space-y-4 text-sm leading-relaxed text-ink-muted sm:text-base">
              <p>
                I&apos;m Kamraan, the founder of this online store. My vision is to make online
                shopping simple, convenient, and enjoyable by bringing quality products and a
                reliable shopping experience directly to your doorstep.
              </p>

              <p className="rounded-xl border-l-4 border-brand-500 bg-white/80 px-4 py-3 text-ink">
                I started this journey with a simple idea:{" "}
                <strong className="font-semibold">
                  Everyone deserves quality products, fair prices, and a shopping experience they
                  can trust.
                </strong>
              </p>

              <p>
                Our focus is on offering carefully selected products, maintaining quality,
                providing excellent customer support, and building long-term relationships with our
                customers.
              </p>

              <p>
                This is more than just an online store; it&apos;s a journey built on passion,
                trust, and a commitment to serving you better every day.
              </p>

              <p className="font-semibold text-ink">
                Thank you for being a part of our journey.
              </p>
            </div>

            <div className="mt-6 flex flex-wrap items-end justify-between gap-4 border-t border-brand-200/70 pt-5">
              <div>
                <p className="text-xs text-ink-muted">Warm regards,</p>
                <p className="mt-0.5 font-serif text-lg font-bold text-ink">Kamraan</p>
                <p className="text-xs font-semibold uppercase tracking-wider text-brand-700">
                  Founder
                </p>
              </div>

              {showAboutLink && (
                <Link
                  href="/about"
                  className="inline-flex min-h-[42px] items-center gap-2 rounded-xl border border-surface-border bg-white px-4 py-2.5 text-sm font-semibold text-ink transition hover:border-brand-300 hover:bg-brand-50"
                >
                  Read More About Us
                  <ArrowRight className="h-4 w-4" />
                </Link>
              )}
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
