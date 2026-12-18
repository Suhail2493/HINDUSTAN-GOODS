"use client";

import React, { useEffect, useState } from "react";
import { X } from "lucide-react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { formatCurrency, formatDate } from "@/lib/format";
import type { OrderDetailDto, OrderSummaryDto, PagedResponse } from "@/types";
import { Badge, Button, Pagination } from "@/components/common/ui";

export default function AdminOrdersPage() {
  const { notify } = useToast();
  const [orders, setOrders] = useState<PagedResponse<OrderSummaryDto> | null>(null);
  const [q, setQ] = useState("");
  const [orderStatus, setOrderStatus] = useState("");
  const [paymentStatus, setPaymentStatus] = useState("");
  const [page, setPage] = useState(0);

  const [selected, setSelected] = useState<OrderDetailDto | null>(null);
  const [courier, setCourier] = useState("");
  const [tracking, setTracking] = useState("");
  const [refundReason, setRefundReason] = useState("");

  const load = () => {
    adminService
      .listOrders({
        q: q || undefined,
        orderStatus: orderStatus || undefined,
        paymentStatus: paymentStatus || undefined,
        page,
        size: 15,
      })
      .then(setOrders)
      .catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, [q, orderStatus, paymentStatus, page]);

  const openOrder = async (orderNumber: string) => {
    try {
      const detail = await adminService.getOrder(orderNumber);
      setSelected(detail);
      setCourier(detail.shipment?.courierName || "");
      setTracking(detail.shipment?.trackingNumber || "");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleStatusChange = async (nextStatus: string) => {
    if (!selected) return;
    try {
      const updated = await adminService.updateOrderStatus(selected.orderNumber, { orderStatus: nextStatus });
      setSelected(updated);
      notify(`Order updated to ${nextStatus}`);
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleSaveShipment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    try {
      const updated = await adminService.updateShipment(selected.orderNumber, {
        courierName: courier,
        trackingNumber: tracking,
        deliveryStatus: "IN_TRANSIT",
      });
      setSelected(updated);
      notify("Shipment tracking saved & customer notified");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleRefund = async () => {
    if (!selected || !refundReason.trim()) {
      notify("Enter a refund reason", "error");
      return;
    }
    try {
      await adminService.initiateRefund(selected.orderNumber, { reason: refundReason.trim() });
      setRefundReason("");
      notify("Refund initiated via Razorpay");
      openOrder(selected.orderNumber);
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">Prepaid Orders &amp; Fulfillment</h1>

      <div className="grid gap-3 sm:grid-cols-3">
        <input
          type="search"
          value={q}
          onChange={(e) => {
            setPage(0);
            setQ(e.target.value);
          }}
          placeholder="Search order #, email, customer..."
          className="h-10 rounded-xl border border-surface-border bg-white px-3 text-sm"
        />
        <select
          value={orderStatus}
          onChange={(e) => {
            setPage(0);
            setOrderStatus(e.target.value);
          }}
          className="h-10 rounded-xl border border-surface-border bg-white px-3 text-sm"
          aria-label="Filter order status"
        >
          <option value="">All Order Statuses</option>
          {["PENDING_PAYMENT", "CONFIRMED", "PROCESSING", "SHIPPED", "DELIVERED", "CANCELLED", "RETURN_REQUESTED", "RETURNED"].map((s) => (
            <option key={s} value={s}>{s}</option>
          ))}
        </select>
        <select
          value={paymentStatus}
          onChange={(e) => {
            setPage(0);
            setPaymentStatus(e.target.value);
          }}
          className="h-10 rounded-xl border border-surface-border bg-white px-3 text-sm"
          aria-label="Filter payment status"
        >
          <option value="">All Payment Statuses</option>
          {["CREATED", "PENDING", "PAID", "FAILED", "REFUNDED", "PARTIALLY_REFUNDED"].map((s) => (
            <option key={s} value={s}>{s}</option>
          ))}
        </select>
      </div>

      {/* Selected Order Inspector */}
      {selected && (
        <div className="rounded-2xl border border-surface-border bg-white p-5 shadow-card">
          <div className="flex items-center justify-between border-b border-surface-border pb-3">
            <div>
              <h2 className="font-serif text-lg font-bold">Order #{selected.orderNumber}</h2>
              <p className="text-xs text-ink-muted">{selected.customerName} ({selected.customerEmail})</p>
            </div>
            <button type="button" onClick={() => setSelected(null)} className="rounded-lg p-1.5 hover:bg-surface-muted">
              <X className="h-5 w-5" />
            </button>
          </div>

          <div className="mt-4 grid gap-6 lg:grid-cols-2">
            <div className="space-y-4">
              <div className="flex flex-wrap gap-2">
                <Badge tone="brand">{selected.orderStatus}</Badge>
                <Badge tone={selected.paymentStatus === "PAID" ? "success" : "warning"}>
                  Payment: {selected.paymentStatus}
                </Badge>
                <Badge tone="neutral">{formatCurrency(selected.totalAmount)}</Badge>
              </div>

              <div>
                <p className="text-xs font-semibold uppercase text-ink-subtle">Update Fulfillment Status</p>
                <div className="mt-2 flex flex-wrap gap-2">
                  {["PROCESSING", "SHIPPED", "DELIVERED", "CANCELLED"].map((st) => (
                    <Button key={st} size="sm" variant="outline" onClick={() => handleStatusChange(st)}>
                      {st}
                    </Button>
                  ))}
                </div>
              </div>

              <form onSubmit={handleSaveShipment} className="space-y-2 rounded-xl bg-surface-muted p-4">
                <p className="text-xs font-semibold uppercase text-ink-subtle">Shipment &amp; Tracking</p>
                <div className="grid gap-2 sm:grid-cols-2">
                  <input
                    required
                    value={courier}
                    onChange={(e) => setCourier(e.target.value)}
                    placeholder="Courier (e.g. BlueDart)"
                    className="h-9 rounded-lg border border-surface-border bg-white px-3 text-sm"
                  />
                  <input
                    required
                    value={tracking}
                    onChange={(e) => setTracking(e.target.value)}
                    placeholder="Tracking Number"
                    className="h-9 rounded-lg border border-surface-border bg-white px-3 text-sm"
                  />
                </div>
                <Button type="submit" size="sm">Mark Shipped &amp; Save Tracking</Button>
              </form>
            </div>

            <div className="space-y-4 text-sm">
              <div>
                <p className="text-xs font-semibold uppercase text-ink-subtle">Items</p>
                <ul className="mt-2 space-y-1">
                  {selected.items.map((i) => (
                    <li key={i.id} className="flex justify-between">
                      <span>{i.productName} x{i.quantity}</span>
                      <span className="font-semibold">{formatCurrency(i.lineTotal)}</span>
                    </li>
                  ))}
                </ul>
              </div>

              {selected.paymentStatus === "PAID" && (
                <div className="rounded-xl border border-rose-200 bg-rose-50/50 p-4">
                  <p className="text-xs font-semibold uppercase text-rose-800">Razorpay Refund</p>
                  <div className="mt-2 flex gap-2">
                    <input
                      value={refundReason}
                      onChange={(e) => setRefundReason(e.target.value)}
                      placeholder="Refund reason..."
                      className="h-9 flex-1 rounded-lg border border-surface-border bg-white px-3 text-sm"
                    />
                    <Button size="sm" variant="danger" onClick={handleRefund}>
                      Issue Refund
                    </Button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Mobile Cards */}
      <div className="space-y-3 md:hidden">
        {orders?.items.map((o) => (
          <div key={o.id} className="rounded-2xl border border-surface-border bg-white p-4 text-sm">
            <div className="flex items-center justify-between gap-2">
              <span className="font-semibold">#{o.orderNumber}</span>
              <span className="font-bold">{formatCurrency(o.totalAmount)}</span>
            </div>
            <p className="mt-1 text-xs text-ink-muted">{o.customerName} &bull; {formatDate(o.createdAt)}</p>
            <div className="mt-2 flex flex-wrap gap-1.5">
              <Badge tone="brand">{o.orderStatus}</Badge>
              <Badge tone={o.paymentStatus === "PAID" ? "success" : "warning"}>{o.paymentStatus}</Badge>
            </div>
            <Button size="sm" variant="outline" onClick={() => openOrder(o.orderNumber)} className="mt-3 w-full">
              Manage Order
            </Button>
          </div>
        ))}
      </div>

      {/* Desktop Table */}
      <div className="hidden overflow-x-auto rounded-2xl border border-surface-border bg-white md:block">
        <table className="w-full text-left text-sm">
          <thead className="border-b border-surface-border bg-surface-muted text-xs uppercase text-ink-subtle">
            <tr>
              <th className="px-4 py-3">Order #</th>
              <th className="px-4 py-3">Customer</th>
              <th className="px-4 py-3">Order Status</th>
              <th className="px-4 py-3">Payment</th>
              <th className="px-4 py-3">Total</th>
              <th className="px-4 py-3 text-right">Action</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-surface-border">
            {orders?.items.map((o) => (
              <tr key={o.id}>
                <td className="px-4 py-3 font-semibold">{o.orderNumber}</td>
                <td className="px-4 py-3">
                  <p>{o.customerName}</p>
                  <p className="text-xs text-ink-subtle">{o.customerEmail}</p>
                </td>
                <td className="px-4 py-3"><Badge tone="brand">{o.orderStatus}</Badge></td>
                <td className="px-4 py-3">
                  <Badge tone={o.paymentStatus === "PAID" ? "success" : "warning"}>{o.paymentStatus}</Badge>
                </td>
                <td className="px-4 py-3 font-semibold">{formatCurrency(o.totalAmount)}</td>
                <td className="px-4 py-3 text-right">
                  <Button size="sm" variant="outline" onClick={() => openOrder(o.orderNumber)}>
                    Manage
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {orders && <Pagination page={orders.page} totalPages={orders.totalPages} onPageChange={setPage} />}
    </div>
  );
}
