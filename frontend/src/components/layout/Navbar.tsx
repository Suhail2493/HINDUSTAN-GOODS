"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  Heart,
  Menu,
  Search,
  ShieldCheck,
  ShoppingBag,
  User,
  X,
  ChevronRight,
} from "lucide-react";
import { useAuth } from "@/contexts/AuthContext";
import { useCart } from "@/contexts/CartContext";
import { catalogService } from "@/services";
import { formatCurrency, getAdminAccess } from "@/lib/format";
import type { CategoryDto, ProductSummaryDto } from "@/types";

export function Navbar() {
  const router = useRouter();
  const { user, logout } = useAuth();
  const { cart } = useCart();

  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [mobileSearchOpen, setMobileSearchOpen] = useState(false);
  const [query, setQuery] = useState("");
  const [suggestions, setSuggestions] = useState<{ products: ProductSummaryDto[]; brands: string[] } | null>(null);
  const [categories, setCategories] = useState<CategoryDto[]>([]);

  useEffect(() => {
    catalogService
      .listCategories()
      .then(setCategories)
      .catch(() => undefined);
  }, []);

  useEffect(() => {
    const trimmed = query.trim();
    if (trimmed.length < 2) {
      setSuggestions(null);
      return;
    }
    const timer = setTimeout(() => {
      catalogService
        .suggestions(trimmed)
        .then(setSuggestions)
        .catch(() => setSuggestions(null));
    }, 220);
    return () => clearTimeout(timer);
  }, [query]);

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = query.trim();
    setSuggestions(null);
    setMobileSearchOpen(false);
    router.push(trimmed ? `/products?q=${encodeURIComponent(trimmed)}` : "/products");
  };

  const highlightText = (text: string) => {
    const q = query.trim();
    if (!q) return text;
    const idx = text.toLowerCase().indexOf(q.toLowerCase());
    if (idx < 0) return text;
    return (
      <>
        {text.slice(0, idx)}
        <mark className="rounded bg-brand-200 px-0.5 text-ink">{text.slice(idx, idx + q.length)}</mark>
        {text.slice(idx + q.length)}
      </>
    );
  };

  useEffect(() => {
    if (!mobileMenuOpen) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setMobileMenuOpen(false);
    };
    window.addEventListener("keydown", onKeyDown);
    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [mobileMenuOpen]);

  const isStaff = getAdminAccess(user?.roles);

  return (
    <>
      <header className="sticky top-0 z-40 border-b border-surface-border bg-white/95 backdrop-blur">
      {/* Top reassurance strip */}
      <div className="bg-ink px-2.5 py-1.5 text-center text-[10px] font-medium leading-snug tracking-wide text-white/90 sm:px-4 sm:text-xs">
        100% Secure Prepaid Checkout via UPI, Cards &amp; NetBanking &bull; Free Shipping Over ₹1,499
      </div>

      <div className="mx-auto flex h-14 max-w-7xl items-center justify-between gap-2 px-2.5 sm:h-16 sm:gap-3 sm:px-6 lg:gap-4 lg:px-8">
        {/* Left: Hamburger (< xl) + Logo (never shrinks or truncates into search) */}
        <div className="flex shrink-0 items-center gap-1.5 sm:gap-2.5">
          <button
            type="button"
            onClick={() => setMobileMenuOpen(true)}
            className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-lg text-ink hover:bg-surface-muted min-[380px]:h-9 min-[380px]:w-9 sm:h-10 sm:w-10 xl:hidden"
            aria-label="Open navigation menu"
          >
            <Menu className="h-5 w-5" />
          </button>

          <Link href="/" className="flex shrink-0 items-center gap-1.5 sm:gap-2">
            <span className="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-ink font-serif text-sm font-bold text-white sm:h-8 sm:w-8 sm:text-base">
              H
            </span>
            <span className="whitespace-nowrap font-serif text-[15px] font-bold tracking-tight text-ink sm:text-lg xl:text-xl">
              Hindustan Goods
            </span>
          </Link>
        </div>

        {/* Center Desktop Nav (xl+ only so logo, links, and search never collide) */}
        <nav className="hidden min-w-0 shrink-0 items-center gap-4 xl:flex" aria-label="Primary navigation">
          <Link href="/products" className="whitespace-nowrap text-sm font-medium text-ink-muted transition hover:text-ink">
            Shop All
          </Link>
          {categories.slice(0, 3).map((cat) => (
            <Link
              key={cat.id}
              href={`/category/${cat.slug}`}
              className="max-w-[140px] truncate whitespace-nowrap text-sm font-medium text-ink-muted transition hover:text-ink"
            >
              {cat.name}
            </Link>
          ))}
          <Link href="/about" className="whitespace-nowrap text-sm font-medium text-ink-muted transition hover:text-ink">
            About
          </Link>
        </nav>

        {/* Desktop & Tablet Search Bar (fills remaining space safely without crushing logo) */}
        <div className="relative hidden min-w-0 flex-1 md:block md:max-w-xs lg:max-w-sm xl:max-w-xs">
          <form onSubmit={handleSearchSubmit} className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-subtle" />
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search products, SKU, brand..."
              className="h-10 w-full rounded-full border border-surface-border bg-surface-muted pl-9 pr-4 text-sm text-ink placeholder:text-ink-subtle focus:border-ink focus:bg-white focus:outline-none"
              aria-label="Search products"
            />
          </form>

          {suggestions && (suggestions.products.length > 0 || suggestions.brands.length > 0) && (
            <div className="absolute left-0 right-0 top-12 z-50 min-w-[260px] overflow-hidden rounded-xl border border-surface-border bg-white shadow-xl">
              {suggestions.brands.length > 0 && (
                <div className="border-b border-surface-border px-3 py-2">
                  <p className="text-[11px] font-semibold uppercase tracking-wider text-ink-subtle">Brands</p>
                  <div className="mt-1 flex flex-wrap gap-1.5">
                    {suggestions.brands.map((brand) => (
                      <Link
                        key={brand}
                        href={`/products?brand=${encodeURIComponent(brand)}`}
                        onClick={() => setSuggestions(null)}
                        className="rounded-full bg-surface-muted px-2.5 py-0.5 text-xs font-medium text-ink hover:bg-brand-100"
                      >
                        {highlightText(brand)}
                      </Link>
                    ))}
                  </div>
                </div>
              )}
              <div className="divide-y divide-surface-border">
                {suggestions.products.map((p) => (
                  <Link
                    key={p.id}
                    href={`/products/${p.slug}`}
                    onClick={() => setSuggestions(null)}
                    className="flex items-center justify-between gap-3 px-3 py-2.5 hover:bg-surface-muted"
                  >
                    <div className="min-w-0">
                      <p className="truncate text-sm font-medium text-ink">{highlightText(p.name)}</p>
                      <p className="text-xs text-ink-subtle">
                        {p.categoryName} &bull; {p.sku}
                      </p>
                    </div>
                    <span className="shrink-0 text-sm font-semibold text-ink">
                      {formatCurrency(p.effectivePrice)}
                    </span>
                  </Link>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* Right Actions */}
        <div className="flex shrink-0 items-center gap-0.5 sm:gap-1.5 lg:gap-2">
          <button
            type="button"
            onClick={() => setMobileSearchOpen((v) => !v)}
            className="inline-flex h-8 w-8 items-center justify-center rounded-lg text-ink hover:bg-surface-muted min-[380px]:h-9 min-[380px]:w-9 sm:h-10 sm:w-10 md:hidden"
            aria-label="Toggle search"
          >
            <Search className="h-5 w-5" />
          </button>

          {isStaff && (
            <Link
              href="/admin"
              aria-label="Admin Dashboard"
              title="Admin Dashboard"
              className="hidden h-9 items-center gap-1.5 rounded-lg border border-brand-200 bg-brand-50 px-2 text-xs font-semibold text-brand-900 hover:bg-brand-100 sm:inline-flex lg:px-2.5"
            >
              <ShieldCheck className="h-4 w-4 shrink-0" />
              <span className="hidden lg:inline">Admin</span>
            </Link>
          )}

          <Link
            href="/account/wishlist"
            className="hidden h-10 w-10 items-center justify-center rounded-lg text-ink hover:bg-surface-muted sm:inline-flex"
            aria-label="Wishlist"
          >
            <Heart className="h-5 w-5" />
          </Link>

          <Link
            href={user ? "/account" : "/login"}
            className="inline-flex h-8 items-center gap-1.5 rounded-lg px-1.5 text-sm font-medium text-ink hover:bg-surface-muted min-[380px]:h-9 min-[380px]:px-2 sm:h-10 sm:px-2.5"
            aria-label={user ? "My account" : "Sign in"}
          >
            <User className="h-5 w-5 shrink-0" />
            <span className="hidden max-w-[96px] truncate lg:inline">
              {user ? user.firstName : "Sign in"}
            </span>
          </Link>

          <Link
            href="/cart"
            className="relative inline-flex h-8 items-center gap-1 rounded-lg px-1.5 text-sm font-medium text-ink hover:bg-surface-muted min-[380px]:h-9 min-[380px]:px-2 sm:h-10 sm:gap-1.5 sm:px-2.5"
            aria-label="Shopping bag"
          >
            <ShoppingBag className="h-5 w-5 shrink-0" />
            {(cart?.totalItems ?? 0) > 0 && (
              <span className="inline-flex h-5 min-w-[20px] items-center justify-center rounded-full bg-brand-600 px-1.5 text-[11px] font-bold text-white">
                {cart?.totalItems}
              </span>
            )}
          </Link>
        </div>
      </div>

      {/* Expandable Mobile Search */}
      {mobileSearchOpen && (
        <div className="border-t border-surface-border bg-white px-4 py-3 md:hidden">
          <form onSubmit={handleSearchSubmit} className="flex gap-2">
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search products, SKU, brand..."
              className="h-10 flex-1 rounded-lg border border-surface-border bg-surface-muted px-3 text-sm focus:border-ink focus:bg-white focus:outline-none"
            />
            <button
              type="submit"
              className="h-10 rounded-lg bg-ink px-4 text-sm font-medium text-white"
            >
              Search
            </button>
          </form>
        </div>
      )}

      </header>

      {/* Mobile Navigation Drawer (rendered outside <header> so backdrop-blur does not clip position:fixed) */}
      {mobileMenuOpen && (
        <div
          className="fixed inset-0 z-50 flex xl:hidden"
          role="dialog"
          aria-modal="true"
          aria-label="Browse store navigation"
        >
          <div className="fixed inset-0 bg-black/50" onClick={() => setMobileMenuOpen(false)} />
          <div className="relative z-10 flex h-full w-80 max-w-[85vw] flex-col bg-white p-5 shadow-2xl">
            <div className="flex items-center justify-between border-b border-surface-border pb-4">
              <span className="font-serif text-lg font-bold text-ink">Browse Store</span>
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                className="rounded-lg p-1.5 text-ink hover:bg-surface-muted"
                aria-label="Close navigation menu"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="mt-4 flex-1 space-y-1 overflow-y-auto">
              <Link
                href="/products"
                onClick={() => setMobileMenuOpen(false)}
                className="flex items-center justify-between rounded-lg px-3 py-2.5 text-sm font-semibold text-ink hover:bg-surface-muted"
              >
                All Products <ChevronRight className="h-4 w-4 text-ink-subtle" />
              </Link>
              {categories.map((cat) => (
                <Link
                  key={cat.id}
                  href={`/category/${cat.slug}`}
                  onClick={() => setMobileMenuOpen(false)}
                  className="flex items-center justify-between rounded-lg px-3 py-2.5 text-sm font-medium text-ink-muted hover:bg-surface-muted hover:text-ink"
                >
                  {cat.name} <ChevronRight className="h-4 w-4 text-ink-subtle" />
                </Link>
              ))}
              <div className="my-3 border-t border-surface-border" />
              <Link
                href="/about"
                onClick={() => setMobileMenuOpen(false)}
                className="block rounded-lg px-3 py-2.5 text-sm font-medium text-ink-muted hover:bg-surface-muted"
              >
                About the Founder
              </Link>
              <Link
                href="/account/wishlist"
                onClick={() => setMobileMenuOpen(false)}
                className="block rounded-lg px-3 py-2.5 text-sm font-medium text-ink-muted hover:bg-surface-muted"
              >
                Wishlist
              </Link>
              <Link
                href={user ? "/account" : "/login"}
                onClick={() => setMobileMenuOpen(false)}
                className="block rounded-lg px-3 py-2.5 text-sm font-medium text-ink-muted hover:bg-surface-muted"
              >
                {user ? "My Account & Orders" : "Sign In / Register"}
              </Link>
              {isStaff && (
                <Link
                  href="/admin"
                  onClick={() => setMobileMenuOpen(false)}
                  className="block rounded-lg bg-brand-50 px-3 py-2.5 text-sm font-semibold text-brand-900"
                >
                  Admin Dashboard
                </Link>
              )}
              {user && (
                <button
                  type="button"
                  onClick={() => {
                    logout();
                    setMobileMenuOpen(false);
                  }}
                  className="w-full rounded-lg px-3 py-2.5 text-left text-sm font-medium text-rose-600 hover:bg-rose-50"
                >
                  Sign Out
                </button>
              )}
            </div>
          </div>
        </div>
      )}
    </>
  );
}
