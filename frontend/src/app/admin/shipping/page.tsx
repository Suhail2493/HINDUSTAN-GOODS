"use client";

import React, { useEffect, useState } from "react";
import { adminService, catalogService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Button } from "@/components/common/ui";

export default function AdminShippingPage() {
  const { notify } = useToast();
  const [flatRate, setFlatRate] = useState("99");
  const [freeShippingThreshold, setFreeShippingThreshold] = useState("1499");
  const [estimatedDays, setEstimatedDays] = useState("3-5 business days");
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    catalogService
      .getShippingConfig()
      .then((c) => {
        setFlatRate(String(c.flatRate));
        setFreeShippingThreshold(String(c.freeShippingThreshold));
        setEstimatedDays(c.estimatedDays);
      })
      .catch(() => undefined);
  }, []);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await adminService.updateShippingConfig({
        flatRate: Number(flatRate),
        freeShippingThreshold: Number(freeShippingThreshold),
        estimatedDays,
      });
      notify("Shipping configuration saved");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="max-w-xl space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">Shipping Configuration</h1>
      <form onSubmit={handleSave} className="space-y-4 rounded-2xl border border-surface-border bg-white p-6">
        <div>
          <label className="text-xs font-medium text-ink-muted">Standard Delivery Charge (₹)</label>
          <input
            type="number"
            step="0.01"
            required
            value={flatRate}
            onChange={(e) => setFlatRate(e.target.value)}
            className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
          />
        </div>
        <div>
          <label className="text-xs font-medium text-ink-muted">Free Shipping Threshold (₹)</label>
          <input
            type="number"
            step="0.01"
            required
            value={freeShippingThreshold}
            onChange={(e) => setFreeShippingThreshold(e.target.value)}
            className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
          />
        </div>
        <div>
          <label className="text-xs font-medium text-ink-muted">Estimated Delivery Window</label>
          <input
            required
            value={estimatedDays}
            onChange={(e) => setEstimatedDays(e.target.value)}
            className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
          />
        </div>
        <Button type="submit" loading={saving}>Save Shipping Rules</Button>
      </form>
    </div>
  );
}
