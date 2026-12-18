"use client";

import React, { useEffect, useState } from "react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Badge, Button, Pagination } from "@/components/common/ui";
import type { PagedResponse } from "@/types";

interface InvRow {
  id: number;
  productName: string;
  variantName?: string;
  sku: string;
  quantityAvailable: number;
  quantityReserved: number;
  sellableQuantity: number;
  lowStockThreshold: number;
  lowStock: boolean;
  outOfStock: boolean;
}

export default function AdminInventoryPage() {
  const { notify } = useToast();
  const [data, setData] = useState<PagedResponse<InvRow> | null>(null);
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const [deltas, setDeltas] = useState<Record<number, string>>({});

  const load = () => {
    adminService
      .listInventory(q, page, 20)
      .then((res) => setData(res as unknown as PagedResponse<InvRow>))
      .catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, [q, page]);

  const handleAdjust = async (id: number) => {
    const delta = Number(deltas[id]);
    if (!Number.isInteger(delta) || delta === 0) {
      notify("Enter a non-zero integer stock delta (e.g. +10 or -2)", "error");
      return;
    }
    try {
      await adminService.adjustInventory(id, { quantityDelta: delta, notes: "Admin stock adjustment" });
      setDeltas((prev) => ({ ...prev, [id]: "" }));
      notify("Inventory updated");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">Inventory Management</h1>

      <input
        type="search"
        value={q}
        onChange={(e) => {
          setPage(0);
          setQ(e.target.value);
        }}
        placeholder="Filter by SKU or product name..."
        className="h-10 w-full max-w-md rounded-xl border border-surface-border bg-white px-3 text-sm"
      />

      <div className="space-y-3 md:hidden">
        {data?.items.map((row) => (
          <div key={row.id} className="rounded-2xl border border-surface-border bg-white p-4 text-sm">
            <div className="flex items-start justify-between gap-2">
              <div>
                <p className="font-semibold text-ink">{row.productName}</p>
                <p className="text-xs text-ink-subtle">SKU: {row.sku}</p>
              </div>
              <Badge tone={row.outOfStock ? "danger" : row.lowStock ? "warning" : "success"}>
                {row.sellableQuantity} sellable
              </Badge>
            </div>
            <p className="mt-2 text-xs text-ink-muted">
              Available: {row.quantityAvailable} &bull; Reserved: {row.quantityReserved}
            </p>
            <div className="mt-3 flex gap-2">
              <input
                type="number"
                placeholder="+10 / -2"
                value={deltas[row.id] || ""}
                onChange={(e) => setDeltas((p) => ({ ...p, [row.id]: e.target.value }))}
                className="h-9 w-28 rounded-lg border border-surface-border px-2.5 text-sm"
              />
              <Button size="sm" onClick={() => handleAdjust(row.id)}>Apply</Button>
            </div>
          </div>
        ))}
      </div>

      <div className="hidden overflow-x-auto rounded-2xl border border-surface-border bg-white md:block">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-surface-border bg-surface-muted text-xs uppercase text-ink-subtle">
            <tr>
              <th className="px-4 py-3">SKU</th>
              <th className="px-4 py-3">Product</th>
              <th className="px-4 py-3">Available</th>
              <th className="px-4 py-3">Reserved</th>
              <th className="px-4 py-3">Sellable</th>
              <th className="px-4 py-3 text-right">Adjust Stock</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-surface-border">
            {data?.items.map((row) => (
              <tr key={row.id}>
                <td className="px-4 py-3 font-mono text-xs">{row.sku}</td>
                <td className="px-4 py-3 font-medium text-ink">
                  {row.productName} {row.variantName ? `(${row.variantName})` : ""}
                </td>
                <td className="px-4 py-3">{row.quantityAvailable}</td>
                <td className="px-4 py-3">{row.quantityReserved}</td>
                <td className="px-4 py-3">
                  <Badge tone={row.outOfStock ? "danger" : row.lowStock ? "warning" : "success"}>
                    {row.sellableQuantity}
                  </Badge>
                </td>
                <td className="px-4 py-3 text-right">
                  <div className="inline-flex items-center gap-2">
                    <input
                      type="number"
                      placeholder="+/- qty"
                      value={deltas[row.id] || ""}
                      onChange={(e) => setDeltas((p) => ({ ...p, [row.id]: e.target.value }))}
                      className="h-8 w-24 rounded-lg border border-surface-border px-2 text-xs"
                    />
                    <Button size="sm" onClick={() => handleAdjust(row.id)}>Apply</Button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {data && <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />}
    </div>
  );
}
