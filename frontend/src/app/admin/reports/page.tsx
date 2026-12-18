"use client";

import React from "react";
import { Download } from "lucide-react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Button } from "@/components/common/ui";

const REPORTS = [
  { type: "sales", title: "Sales & Verified Revenue Report", desc: "Daily settled Razorpay revenue and paid order counts." },
  { type: "orders", title: "Orders Report", desc: "All orders with order status, payment status, and totals." },
  { type: "payments", title: "Payments Ledger", desc: "Razorpay gateway order IDs, payment IDs, methods, and statuses." },
  { type: "products", title: "Product Performance Report", desc: "SKUs, prices, ratings, review counts, and total units sold." },
  { type: "customers", title: "Customer Directory Report", desc: "Registered customer accounts, verification status, and join dates." },
  { type: "inventory", title: "Inventory Stock Report", desc: "Available, reserved, sellable quantities, and low-stock thresholds." },
];

export default function AdminReportsPage() {
  const { notify } = useToast();

  const downloadCsv = async (type: string) => {
    try {
      const csvText = await adminService.exportReportCsv(type);
      const blob = new Blob([csvText], { type: "text/csv;charset=utf-8;" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = `report-${type}.csv`;
      a.click();
      URL.revokeObjectURL(url);
      notify(`Downloaded ${type} CSV report`);
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-serif text-2xl font-bold text-ink">Reports &amp; CSV Exports</h1>
        <p className="text-xs text-ink-muted">Export real-time financial, order, inventory, and catalog data as CSV.</p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {REPORTS.map((r) => (
          <div key={r.type} className="flex flex-col justify-between rounded-2xl border border-surface-border bg-white p-5">
            <div>
              <h2 className="text-base font-semibold text-ink">{r.title}</h2>
              <p className="mt-1 text-xs leading-relaxed text-ink-muted">{r.desc}</p>
            </div>
            <Button variant="outline" size="sm" onClick={() => downloadCsv(r.type)} className="mt-4 w-full">
              <Download className="h-4 w-4" /> Export CSV
            </Button>
          </div>
        ))}
      </div>
    </div>
  );
}
