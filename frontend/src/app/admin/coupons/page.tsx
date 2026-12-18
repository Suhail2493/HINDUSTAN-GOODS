"use client";

import React, { useEffect, useState } from "react";
import { Trash2 } from "lucide-react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { formatCurrency } from "@/lib/format";
import { Badge, Button } from "@/components/common/ui";

interface CouponRow {
  id: number;
  code: string;
  description?: string;
  discountType: string;
  discountValue: number;
  minOrderValue: number;
  usedCount: number;
  usageLimit?: number;
  active: boolean;
}

export default function AdminCouponsPage() {
  const { notify } = useToast();
  const [coupons, setCoupons] = useState<CouponRow[]>([]);
  const [code, setCode] = useState("");
  const [discountType, setDiscountType] = useState("PERCENTAGE");
  const [discountValue, setDiscountValue] = useState("10");
  const [minOrderValue, setMinOrderValue] = useState("500");
  const [maxDiscountAmount, setMaxDiscountAmount] = useState("1000");

  const load = () => {
    adminService
      .listCoupons(0)
      .then((res) => setCoupons(res.items as unknown as CouponRow[]))
      .catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, []);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const now = new Date();
      const expiry = new Date(now.getTime() + 90 * 24 * 60 * 60 * 1000);
      await adminService.createCoupon({
        code,
        discountType,
        discountValue: Number(discountValue),
        minOrderValue: Number(minOrderValue),
        maxDiscountAmount: discountType === "PERCENTAGE" && maxDiscountAmount ? Number(maxDiscountAmount) : null,
        perCustomerLimit: 3,
        startsAt: now.toISOString(),
        expiresAt: expiry.toISOString(),
        active: true,
      });
      setCode("");
      notify("Coupon created");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">Coupon Management</h1>

      <form onSubmit={handleCreate} className="grid gap-3 rounded-2xl border border-surface-border bg-white p-5 sm:grid-cols-2 lg:grid-cols-6">
        <input
          required
          value={code}
          onChange={(e) => setCode(e.target.value)}
          placeholder="CODE (e.g. FESTIVE15)"
          className="h-10 rounded-lg border border-surface-border px-3 text-sm uppercase"
        />
        <select
          value={discountType}
          onChange={(e) => setDiscountType(e.target.value)}
          className="h-10 rounded-lg border border-surface-border px-3 text-sm"
        >
          <option value="PERCENTAGE">Percentage (%)</option>
          <option value="FIXED">Fixed (₹)</option>
        </select>
        <input
          required
          type="number"
          step="0.01"
          value={discountValue}
          onChange={(e) => setDiscountValue(e.target.value)}
          placeholder="Discount value"
          className="h-10 rounded-lg border border-surface-border px-3 text-sm"
        />
        <input
          type="number"
          value={minOrderValue}
          onChange={(e) => setMinOrderValue(e.target.value)}
          placeholder="Min order ₹"
          className="h-10 rounded-lg border border-surface-border px-3 text-sm"
        />
        <input
          type="number"
          disabled={discountType !== "PERCENTAGE"}
          value={discountType === "PERCENTAGE" ? maxDiscountAmount : ""}
          onChange={(e) => setMaxDiscountAmount(e.target.value)}
          placeholder="Max discount ₹"
          className="h-10 rounded-lg border border-surface-border px-3 text-sm disabled:bg-surface-muted disabled:text-ink-subtle"
        />
        <Button type="submit">Create Coupon</Button>
      </form>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {coupons.map((c) => (
          <div key={c.id} className="flex items-center justify-between rounded-2xl border border-surface-border bg-white p-4 text-sm">
            <div>
              <div className="flex items-center gap-2">
                <span className="font-mono font-bold text-ink">{c.code}</span>
                <Badge tone={c.active ? "success" : "warning"}>{c.active ? "Active" : "Inactive"}</Badge>
              </div>
              <p className="mt-1 text-xs text-ink-muted">
                {c.discountType === "PERCENTAGE" ? `${c.discountValue}% off` : `${formatCurrency(c.discountValue)} off`}
                {" "} &bull; Min {formatCurrency(c.minOrderValue)} &bull; Used {c.usedCount}x
              </p>
            </div>
            <button
              type="button"
              onClick={() => adminService.deleteCoupon(c.id).then(() => { notify("Coupon deleted", "info"); load(); })}
              className="rounded-lg p-2 text-rose-600 hover:bg-rose-50"
              aria-label="Delete coupon"
            >
              <Trash2 className="h-4 w-4" />
            </button>
          </div>
        ))}
      </div>
    </div>
  );
}
