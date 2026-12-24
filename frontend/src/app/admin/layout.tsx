"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import {
  BarChart3,
  Boxes,
  ClipboardList,
  FolderTree,
  LayoutDashboard,
  LayoutTemplate,
  LogOut,
  Menu,
  MessageSquare,
  Package,
  ScrollText,
  Settings,
  ShoppingBag,
  Ticket,
  Truck,
  Users,
  X,
} from "lucide-react";
import { useAuth } from "@/contexts/AuthContext";
import { getAdminAccess } from "@/lib/format";
import type { RoleName } from "@/types";

interface AdminNavItem {
  href: string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
  roles: RoleName[];
}

const ALL_STAFF: RoleName[] = [
  "SUPER_ADMIN",
  "ADMIN",
  "INVENTORY_MANAGER",
  "ORDER_MANAGER",
  "CUSTOMER_SUPPORT",
];

const ADMIN_NAV: AdminNavItem[] = [
  { href: "/admin", label: "Overview", icon: LayoutDashboard, roles: ["SUPER_ADMIN", "ADMIN", "INVENTORY_MANAGER", "ORDER_MANAGER"] },
  { href: "/admin/products", label: "Products & Media", icon: Package, roles: ["SUPER_ADMIN", "ADMIN", "INVENTORY_MANAGER", "ORDER_MANAGER"] },
  { href: "/admin/categories", label: "Categories", icon: FolderTree, roles: ["SUPER_ADMIN", "ADMIN", "INVENTORY_MANAGER"] },
  { href: "/admin/inventory", label: "Inventory", icon: Boxes, roles: ["SUPER_ADMIN", "ADMIN", "INVENTORY_MANAGER", "ORDER_MANAGER"] },
  { href: "/admin/orders", label: "Orders & Refunds", icon: ShoppingBag, roles: ["SUPER_ADMIN", "ADMIN", "ORDER_MANAGER", "CUSTOMER_SUPPORT"] },
  { href: "/admin/customers", label: "Customers & Roles", icon: Users, roles: ["SUPER_ADMIN", "ADMIN", "CUSTOMER_SUPPORT", "ORDER_MANAGER"] },
  { href: "/admin/reviews", label: "Reviews", icon: MessageSquare, roles: ["SUPER_ADMIN", "ADMIN", "CUSTOMER_SUPPORT"] },
  { href: "/admin/coupons", label: "Coupons", icon: Ticket, roles: ["SUPER_ADMIN", "ADMIN", "ORDER_MANAGER"] },
  { href: "/admin/shipping", label: "Shipping", icon: Truck, roles: ["SUPER_ADMIN", "ADMIN", "ORDER_MANAGER"] },
  { href: "/admin/homepage", label: "Homepage CMS", icon: LayoutTemplate, roles: ["SUPER_ADMIN", "ADMIN"] },
  { href: "/admin/reports", label: "Reports & CSV", icon: BarChart3, roles: ["SUPER_ADMIN", "ADMIN", "ORDER_MANAGER", "INVENTORY_MANAGER"] },
  { href: "/admin/settings", label: "Store Settings", icon: Settings, roles: ["SUPER_ADMIN", "ADMIN"] },
  { href: "/admin/audit-logs", label: "Audit Logs", icon: ScrollText, roles: ["SUPER_ADMIN", "ADMIN"] },
];

export default function AdminLayout({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const { user, loading, logout } = useAuth();
  const [drawerOpen, setDrawerOpen] = useState(false);

  const hasAccess = getAdminAccess(user?.roles);

  useEffect(() => {
    if (!loading && !user) {
      router.replace(`/login?redirect=${encodeURIComponent(pathname || "/admin")}`);
    }
  }, [loading, user, router, pathname]);

  if (loading || !user) {
    return <div className="flex min-h-screen items-center justify-center text-sm text-ink-muted">Loading admin console...</div>;
  }

  if (!hasAccess) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center p-6 text-center">
        <ClipboardList className="h-10 w-10 text-rose-600" />
        <h1 className="mt-4 font-serif text-2xl font-bold text-ink">Admin Access Required</h1>
        <p className="mt-2 max-w-md text-sm text-ink-muted">
          Your account ({user.email}) does not have administrator permissions.
        </p>
        <Link href="/" className="mt-5 rounded-xl bg-ink px-5 py-2.5 text-sm font-semibold text-white">
          Return to Storefront
        </Link>
      </div>
    );
  }

  const visibleNav = ADMIN_NAV.filter((item) =>
    user.roles.some((r) => item.roles.includes(r))
  );

  const SidebarContent = (
    <div className="flex h-full flex-col bg-ink text-white">
      <div className="flex h-16 items-center justify-between border-b border-white/10 px-5">
        <Link href="/admin" className="font-serif text-lg font-bold tracking-tight">
          Hindustan Admin
        </Link>
        <button
          type="button"
          onClick={() => setDrawerOpen(false)}
          className="rounded-lg p-1 text-neutral-300 hover:bg-white/10 lg:hidden"
          aria-label="Close admin sidebar"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      <nav className="flex-1 space-y-1 overflow-y-auto p-3" aria-label="Admin navigation">
        {visibleNav.map((item) => {
          const active =
            item.href === "/admin" ? pathname === "/admin" : pathname?.startsWith(item.href);
          const Icon = item.icon;
          return (
            <Link
              key={item.href}
              href={item.href}
              onClick={() => setDrawerOpen(false)}
              className={`flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
                active ? "bg-brand-600 text-white" : "text-neutral-300 hover:bg-white/10 hover:text-white"
              }`}
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span className="truncate">{item.label}</span>
            </Link>
          );
        })}
      </nav>

      <div className="border-t border-white/10 p-4 text-xs">
        <p className="truncate font-semibold text-white">{user.firstName} {user.lastName}</p>
        <p className="truncate text-neutral-400">{user.roles.filter((r) => ALL_STAFF.includes(r)).join(", ")}</p>
        <div className="mt-3 flex gap-2">
          <Link
            href="/"
            className="flex-1 rounded-lg border border-white/15 px-2.5 py-1.5 text-center text-neutral-200 hover:bg-white/10"
          >
            Storefront
          </Link>
          <button
            type="button"
            onClick={() => logout().then(() => router.push("/login"))}
            className="inline-flex items-center justify-center rounded-lg border border-white/15 px-2.5 py-1.5 text-rose-300 hover:bg-white/10"
            aria-label="Sign out"
          >
            <LogOut className="h-4 w-4" />
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-screen bg-surface-muted">
      {/* Desktop Sidebar */}
      <aside className="hidden w-64 shrink-0 lg:block">{SidebarContent}</aside>

      {/* Mobile Drawer */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div className="fixed inset-0 bg-black/60" onClick={() => setDrawerOpen(false)} />
          <div className="relative z-10 w-72 max-w-[85vw]">{SidebarContent}</div>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        {/* Top Bar */}
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between border-b border-surface-border bg-white px-4 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setDrawerOpen(true)}
              className="inline-flex h-10 w-10 items-center justify-center rounded-lg border border-surface-border text-ink hover:bg-surface-muted lg:hidden"
              aria-label="Open admin menu"
            >
              <Menu className="h-5 w-5" />
            </button>
            <span className="text-sm font-semibold text-ink">Control Center &bull; Prepaid Only</span>
          </div>
          <Link href="/" className="text-xs font-semibold text-brand-700 hover:underline">
            View Live Store &rarr;
          </Link>
        </header>

        <main className="min-w-0 flex-1 overflow-x-hidden p-3 sm:p-6 lg:p-8">{children}</main>
      </div>
    </div>
  );
}
