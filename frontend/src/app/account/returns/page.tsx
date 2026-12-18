"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { RotateCcw } from "lucide-react";
import { accountService } from "@/services";
import { formatCurrency, formatDate } from "@/lib/format";
import type { RefundDto, ReturnDto } from "@/types";
import { Badge, EmptyState } from "@/components/common/ui";

export default function ReturnsAndRefundsPage() {
  const [returns, setReturns] = useState<ReturnDto[]>([]);
  const [refunds, setRefunds] = useState<RefundDto[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    Promise.all([accountService.listReturns(), accountService.listRefunds()])
      .then(([ret, ref]) => {
        setReturns(ret);
        setRefunds(ref);
      })
      .finally(() => setLoading(false));
  }, []);

  if (!loading && returns.length === 0 && refunds.length === 0) {
    return (
      <EmptyState
        icon={<RotateCcw className="h-10 w-10" />}
        title="No returns or refunds"
        description="Any return requests or prepaid Razorpay refunds on your orders will appear here."
      />
    );
  }

  return (
    <div className="space-y-8">
      <section>
        <h1 className="font-serif text-2xl font-bold text-ink">Return Requests</h1>
        <div className="mt-4 space-y-3">
          {returns.map((r) => (
            <div key={r.id} className="rounded-2xl border border-surface-border bg-white p-5 text-sm">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <Link href={`/account/orders/${r.orderNumber}`} className="font-semibold text-ink hover:underline">
                  Order #{r.orderNumber}
                </Link>
                <Badge tone={r.status === "REJECTED" ? "danger" : "brand"}>{r.status}</Badge>
              </div>
              <p className="mt-2 text-ink-muted">Reason: {r.reason}</p>
              {r.adminNotes && <p className="mt-1 text-xs text-ink-subtle">Notes: {r.adminNotes}</p>}
              <p className="mt-1 text-xs text-ink-subtle">Requested {formatDate(r.requestedAt)}</p>
            </div>
          ))}
        </div>
      </section>

      <section>
        <h2 className="font-serif text-xl font-bold text-ink">Refund History</h2>
        <div className="mt-4 space-y-3">
          {refunds.map((rf) => (
            <div key={rf.id} className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-surface-border bg-white p-5 text-sm">
              <div>
                <p className="font-semibold text-ink">Order #{rf.orderNumber}</p>
                <p className="text-xs text-ink-subtle">
                  Ref: {rf.gatewayRefundId || "Processing"} &bull; {formatDate(rf.createdAt)}
                </p>
                {rf.reason && <p className="mt-1 text-xs text-ink-muted">{rf.reason}</p>}
              </div>
              <div className="text-right">
                <p className="font-bold text-ink">{formatCurrency(rf.amount, rf.currency)}</p>
                <Badge tone="success">{rf.status}</Badge>
              </div>
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}
