"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { AlertTriangle, IndianRupee, Package, ShoppingBag, Users } from "lucide-react";
import { adminService } from "@/services";
import { formatCurrency } from "@/lib/format";
import type { DashboardOverviewDto } from "@/types";
import { Badge, Skeleton } from "@/components/common/ui";

export default function AdminOverviewPage() {
  const [period, setPeriod] = useState("daily");
  const [data, setData] = useState<DashboardOverviewDto | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    adminService
      .getOverview(period)
      .then(setData)
      .catch(() => setData(null))
      .finally(() => setLoading(false));
  }, [period]);

  if (loading) {
    return (
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {Array.from({ length: 4 }).map((_, i) => (
          <Skeleton key={i} className="h-28 w-full" />
        ))}
      </div>
    );
  }

  if (!data) {
    return <p className="text-sm text-ink-muted">Unable to load analytics overview.</p>;
  }

  const maxRev = Math.max(1, ...data.salesSeries.map((s) => Number(s.revenue || 0)));

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-serif text-2xl font-bold text-ink sm:text-3xl">Dashboard Overview</h1>
          <p className="text-xs text-ink-muted">
            Revenue reflects verified settled Razorpay payments minus processed refunds.
          </p>
        </div>

        <select
          value={period}
          onChange={(e) => setPeriod(e.target.value)}
          className="h-10 rounded-lg border border-surface-border bg-white px-3 text-sm font-medium"
          aria-label="Sales chart period"
        >
          <option value="daily">Daily Sales</option>
          <option value="weekly">Weekly Sales</option>
          <option value="monthly">Monthly Sales</option>
          <option value="yearly">Yearly Sales</option>
        </select>
      </div>

      {/* Primary KPIs */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <div className="rounded-2xl border border-surface-border bg-white p-5">
          <div className="flex items-center justify-between text-ink-muted">
            <span className="text-xs font-semibold uppercase">Net Verified Revenue</span>
            <IndianRupee className="h-4 w-4 text-emerald-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-ink">{formatCurrency(data.totalRevenue)}</p>
          <p className="mt-1 text-xs text-ink-subtle">
            Refunded: {formatCurrency(data.totalRefunds)}
          </p>
        </div>

        <div className="rounded-2xl border border-surface-border bg-white p-5">
          <div className="flex items-center justify-between text-ink-muted">
            <span className="text-xs font-semibold uppercase">Total / Paid Orders</span>
            <ShoppingBag className="h-4 w-4 text-brand-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-ink">
            {data.totalOrders ?? data.totalPaidOrders} <span className="text-sm font-medium text-ink-muted">({data.totalPaidOrders} paid)</span>
          </p>
          <p className="mt-1 text-xs text-ink-subtle">Pending payment: {data.pendingOrders}</p>
        </div>

        <div className="rounded-2xl border border-surface-border bg-white p-5">
          <div className="flex items-center justify-between text-ink-muted">
            <span className="text-xs font-semibold uppercase">Customers</span>
            <Users className="h-4 w-4 text-brand-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-ink">{data.totalCustomers}</p>
        </div>

        <div className="rounded-2xl border border-surface-border bg-white p-5">
          <div className="flex items-center justify-between text-ink-muted">
            <span className="text-xs font-semibold uppercase">Catalog Products</span>
            <Package className="h-4 w-4 text-brand-600" />
          </div>
          <p className="mt-2 text-2xl font-bold text-ink">{data.totalProducts}</p>
        </div>
      </div>

      {/* Order Status Breakdown */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
        {[
          { label: "Pending Payment", val: data.pendingOrders },
          { label: "Confirmed", val: data.confirmedOrders },
          { label: "Processing", val: data.processingOrders },
          { label: "Shipped", val: data.shippedOrders },
          { label: "Delivered", val: data.deliveredOrders },
          { label: "Cancelled", val: data.cancelledOrders },
        ].map((s) => (
          <div key={s.label} className="rounded-xl border border-surface-border bg-white p-3.5 text-center">
            <p className="text-xs text-ink-muted">{s.label}</p>
            <p className="mt-1 text-xl font-bold text-ink">{s.val}</p>
          </div>
        ))}
      </div>

      {/* Responsive Revenue Chart */}
      <div className="rounded-2xl border border-surface-border bg-white p-5">
        <h2 className="text-base font-semibold text-ink">Verified Revenue ({period})</h2>
        {data.salesSeries.length === 0 ? (
          <p className="mt-4 text-sm text-ink-muted">No settled prepaid orders recorded in this period yet.</p>
        ) : (
          <div className="mt-5 flex h-52 items-end gap-3 overflow-x-auto pb-2">
            {data.salesSeries.map((point) => {
              const pct = Math.max(6, Math.round((Number(point.revenue) / maxRev) * 100));
              return (
                <div key={point.label} className="flex min-w-[56px] flex-1 flex-col items-center gap-1.5">
                  <span className="text-[10px] font-semibold text-ink">
                    {formatCurrency(point.revenue)}
                  </span>
                  <div className="flex h-36 w-full max-w-[44px] items-end rounded-lg bg-surface-muted p-1">
                    <div
                      className="w-full rounded-md bg-brand-600 transition-all"
                      style={{ height: `${pct}%` }}
                    />
                  </div>
                  <span className="text-[10px] text-ink-subtle">{point.label}</span>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Recent Orders & Low Stock */}
      <div className="grid gap-6 lg:grid-cols-2">
        <div className="rounded-2xl border border-surface-border bg-white p-5">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-ink">Recent Orders</h2>
            <Link href="/admin/orders" className="text-xs font-semibold text-brand-700 hover:underline">
              View all
            </Link>
          </div>
          <div className="mt-4 space-y-3">
            {data.recentOrders.map((o) => (
              <div key={o.id} className="flex items-center justify-between gap-2 border-b border-surface-border pb-2.5 text-sm last:border-0">
                <div className="min-w-0">
                  <p className="truncate font-semibold text-ink">#{o.orderNumber}</p>
                  <p className="truncate text-xs text-ink-subtle">{o.customerName}</p>
                </div>
                <div className="flex items-center gap-2">
                  <Badge tone={o.paymentStatus === "PAID" ? "success" : "warning"}>{o.paymentStatus}</Badge>
                  <span className="font-semibold">{formatCurrency(o.totalAmount)}</span>
                </div>
              </div>
            ))}
          </div>
        </div>

        <div className="rounded-2xl border border-surface-border bg-white p-5">
          <div className="flex items-center justify-between">
            <h2 className="flex items-center gap-2 text-base font-semibold text-ink">
              <AlertTriangle className="h-4 w-4 text-amber-600" /> Low-Stock Alerts
            </h2>
            <Link href="/admin/inventory" className="text-xs font-semibold text-brand-700 hover:underline">
              Manage stock
            </Link>
          </div>
          <div className="mt-4 space-y-3">
            {data.lowStockProducts.length === 0 ? (
              <p className="text-sm text-ink-muted">All SKUs have healthy stock levels.</p>
            ) : (
              data.lowStockProducts.map((item) => (
                <div key={item.sku} className="flex items-center justify-between gap-2 border-b border-surface-border pb-2.5 text-sm last:border-0">
                  <div className="min-w-0">
                    <p className="truncate font-semibold text-ink">{item.productName}</p>
                    <p className="text-xs text-ink-subtle">SKU: {item.sku}</p>
                  </div>
                  <Badge tone={item.sellableQuantity === 0 ? "danger" : "warning"}>
                    {item.sellableQuantity} left
                  </Badge>
                </div>
              ))
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
