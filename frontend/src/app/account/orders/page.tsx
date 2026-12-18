"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { Package } from "lucide-react";
import { accountService } from "@/services";
import { formatCurrency, formatDate } from "@/lib/format";
import type { OrderSummaryDto, PagedResponse } from "@/types";
import { Badge, Button, EmptyState, Pagination, Skeleton } from "@/components/common/ui";

export default function MyOrdersPage() {
  const [data, setData] = useState<PagedResponse<OrderSummaryDto> | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    accountService
      .listOrders(page, 10)
      .then(setData)
      .finally(() => setLoading(false));
  }, [page]);

  if (loading) {
    return (
      <div className="space-y-3">
        <Skeleton className="h-24 w-full" />
        <Skeleton className="h-24 w-full" />
      </div>
    );
  }

  if (!data || data.items.length === 0) {
    return (
      <EmptyState
        icon={<Package className="h-10 w-10" />}
        title="No orders yet"
        description="Once you place a prepaid order, you can track shipping and download details here."
        action={<Link href="/products"><Button>Start Shopping</Button></Link>}
      />
    );
  }

  return (
    <div className="space-y-4">
      <h1 className="font-serif text-2xl font-bold text-ink">My Orders</h1>

      {data.items.map((order) => (
        <div
          key={order.id}
          className="flex flex-col justify-between gap-4 rounded-2xl border border-surface-border bg-white p-5 sm:flex-row sm:items-center"
        >
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="font-semibold text-ink">#{order.orderNumber}</span>
              <Badge tone={order.orderStatus === "CANCELLED" ? "danger" : order.orderStatus === "DELIVERED" ? "success" : "brand"}>
                {order.orderStatus.replace(/_/g, " ")}
              </Badge>
              <Badge tone={order.paymentStatus === "PAID" ? "success" : order.paymentStatus === "FAILED" ? "danger" : "warning"}>
                Payment: {order.paymentStatus}
              </Badge>
            </div>
            <p className="mt-1 text-xs text-ink-muted">
              {order.itemCount} item(s) &bull; Placed {formatDate(order.createdAt)}
            </p>
          </div>

          <div className="flex items-center justify-between gap-4 sm:justify-end">
            <span className="text-base font-bold text-ink">{formatCurrency(order.totalAmount)}</span>
            <Link href={`/account/orders/${order.orderNumber}`}>
              <Button variant="outline" size="sm">View &amp; Track</Button>
            </Link>
          </div>
        </div>
      ))}

      <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />
    </div>
  );
}
