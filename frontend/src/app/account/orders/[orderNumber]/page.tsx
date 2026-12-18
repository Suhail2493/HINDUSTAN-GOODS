"use client";

import React, { useEffect, useState } from "react";
import { useParams } from "next/navigation";
import Link from "next/link";
import { RefreshCw, Truck } from "lucide-react";
import { accountService, checkoutService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { formatCurrency, formatDate } from "@/lib/format";
import type { OrderDetailDto } from "@/types";
import { Badge, Button, ConfirmDialog, Skeleton } from "@/components/common/ui";

export default function OrderDetailPage() {
  const { orderNumber } = useParams<{ orderNumber: string }>();
  const { notify } = useToast();

  const [order, setOrder] = useState<OrderDetailDto | null>(null);
  const [loading, setLoading] = useState(true);
  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  const [returnReason, setReturnReason] = useState("");
  const [returnOpen, setReturnOpen] = useState(false);

  const loadOrder = () => {
    setLoading(true);
    accountService
      .getOrder(orderNumber)
      .then(setOrder)
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    if (orderNumber) loadOrder();
  }, [orderNumber]);

  const handleRetryPayment = async () => {
    if (!order || !window.Razorpay) {
      notify("Razorpay Checkout unavailable. Refresh and try again.", "error");
      return;
    }
    try {
      const retry = await checkoutService.retryPayment(order.orderNumber);
      const rzp = new window.Razorpay({
        key: retry.razorpayKeyId || process.env.NEXT_PUBLIC_RAZORPAY_KEY_ID,
        amount: retry.amountPaise,
        currency: retry.currency,
        name: "Hindustan Goods",
        description: `Retry Prepaid Order #${retry.orderNumber}`,
        order_id: retry.razorpayOrderId,
        handler: async (resp: {
          razorpay_order_id: string;
          razorpay_payment_id: string;
          razorpay_signature: string;
        }) => {
          await checkoutService.verifyPayment({
            orderNumber: retry.orderNumber,
            razorpayOrderId: resp.razorpay_order_id,
            razorpayPaymentId: resp.razorpay_payment_id,
            razorpaySignature: resp.razorpay_signature,
          });
          notify("Payment verified and order confirmed!");
          loadOrder();
        },
      });
      rzp.open();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleCancel = async () => {
    if (!order) return;
    setCancelling(true);
    try {
      const updated = await accountService.cancelOrder(order.orderNumber, "Cancelled by customer");
      setOrder(updated);
      setCancelOpen(false);
      notify("Order cancelled");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    } finally {
      setCancelling(false);
    }
  };

  const handleReturnSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!order) return;
    try {
      await accountService.requestReturn(order.orderNumber, { reason: returnReason });
      setReturnOpen(false);
      setReturnReason("");
      notify("Return request submitted");
      loadOrder();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  if (loading || !order) {
    return <Skeleton className="h-64 w-full" />;
  }

  const canRetry = order.orderStatus === "PENDING_PAYMENT" && order.paymentStatus !== "PAID";
  const canCancel = ["PENDING_PAYMENT", "CONFIRMED", "PROCESSING"].includes(order.orderStatus);
  const canReturn = order.orderStatus === "DELIVERED" && order.paymentStatus === "PAID";

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <Link href="/account/orders" className="text-xs font-medium text-brand-700 hover:underline">
            &larr; Back to Orders
          </Link>
          <h1 className="mt-1 font-serif text-2xl font-bold text-ink">Order #{order.orderNumber}</h1>
          <p className="text-xs text-ink-muted">Placed on {formatDate(order.createdAt)}</p>
        </div>

        <div className="flex flex-wrap gap-2">
          <Badge tone="brand">{order.orderStatus.replace(/_/g, " ")}</Badge>
          <Badge tone={order.paymentStatus === "PAID" ? "success" : "warning"}>
            Payment: {order.paymentStatus}
          </Badge>
        </div>
      </div>

      {/* Actions */}
      {(canRetry || canCancel || canReturn) && (
        <div className="flex flex-wrap gap-3 rounded-2xl border border-surface-border bg-white p-4">
          {canRetry && (
            <Button onClick={handleRetryPayment}>
              <RefreshCw className="h-4 w-4" /> Complete / Retry Prepaid Payment
            </Button>
          )}
          {canCancel && (
            <Button variant="danger" onClick={() => setCancelOpen(true)}>
              Cancel Order
            </Button>
          )}
          {canReturn && (
            <Button variant="outline" onClick={() => setReturnOpen((v) => !v)}>
              Request Return
            </Button>
          )}
        </div>
      )}

      {returnOpen && (
        <form onSubmit={handleReturnSubmit} className="space-y-3 rounded-2xl border border-surface-border bg-white p-5">
          <h2 className="text-base font-semibold">Request a Return</h2>
          <input
            required
            value={returnReason}
            onChange={(e) => setReturnReason(e.target.value)}
            placeholder="Reason for return (e.g. wrong size, damaged in transit)"
            className="h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
          />
          <Button type="submit">Submit Return Request</Button>
        </form>
      )}

      {/* Shipment Tracking */}
      {order.shipment && (
        <div className="rounded-2xl border border-surface-border bg-white p-5">
          <h2 className="flex items-center gap-2 text-base font-semibold text-ink">
            <Truck className="h-5 w-5 text-brand-600" /> Shipment Tracking
          </h2>
          <div className="mt-3 grid gap-2 text-sm sm:grid-cols-3">
            <div>
              <span className="text-xs text-ink-subtle">Courier</span>
              <p className="font-medium">{order.shipment.courierName || "—"}</p>
            </div>
            <div>
              <span className="text-xs text-ink-subtle">Tracking Number</span>
              <p className="font-medium">{order.shipment.trackingNumber || "—"}</p>
            </div>
            <div>
              <span className="text-xs text-ink-subtle">Status</span>
              <p className="font-medium">{order.shipment.deliveryStatus}</p>
            </div>
          </div>
        </div>
      )}

      {/* Items */}
      <div className="rounded-2xl border border-surface-border bg-white p-5">
        <h2 className="text-base font-semibold text-ink">Items</h2>
        <div className="mt-3 divide-y divide-surface-border">
          {order.items.map((item) => (
            <div key={item.id} className="flex items-center justify-between gap-4 py-3 text-sm">
              <div>
                <p className="font-semibold text-ink">{item.productName}</p>
                <p className="text-xs text-ink-subtle">
                  SKU: {item.sku} {item.variantName ? `• ${item.variantName}` : ""} &bull; Qty: {item.quantity}
                </p>
              </div>
              <span className="font-semibold text-ink">{formatCurrency(item.lineTotal)}</span>
            </div>
          ))}
        </div>

        <dl className="mt-4 space-y-1.5 border-t border-surface-border pt-4 text-sm">
          <div className="flex justify-between">
            <dt className="text-ink-muted">Subtotal</dt>
            <dd>{formatCurrency(order.subtotalAmount)}</dd>
          </div>
          {order.couponDiscountAmount > 0 && (
            <div className="flex justify-between text-emerald-700">
              <dt>Coupon ({order.couponCode})</dt>
              <dd>-{formatCurrency(order.couponDiscountAmount)}</dd>
            </div>
          )}
          <div className="flex justify-between">
            <dt className="text-ink-muted">Shipping</dt>
            <dd>{order.shippingAmount === 0 ? "FREE" : formatCurrency(order.shippingAmount)}</dd>
          </div>
          <div className="flex justify-between border-t border-surface-border pt-2 text-base font-bold">
            <dt>Total (Prepaid {order.paymentMethod})</dt>
            <dd>{formatCurrency(order.totalAmount)}</dd>
          </div>
        </dl>
      </div>

      {/* Address & Payment History */}
      <div className="grid gap-6 md:grid-cols-2">
        <div className="rounded-2xl border border-surface-border bg-white p-5 text-sm">
          <h3 className="font-semibold text-ink">Delivery Address</h3>
          <p className="mt-2 font-medium">{order.shippingFullName}</p>
          <p className="text-ink-muted">{order.shippingLine1}</p>
          {order.shippingLine2 && <p className="text-ink-muted">{order.shippingLine2}</p>}
          <p className="text-ink-muted">
            {order.shippingCity}, {order.shippingState} {order.shippingPostalCode}
          </p>
          <p className="mt-1 text-xs text-ink-subtle">Phone: {order.shippingPhone}</p>
        </div>

        <div className="rounded-2xl border border-surface-border bg-white p-5 text-sm">
          <h3 className="font-semibold text-ink">Payment Transactions</h3>
          <div className="mt-2 space-y-2">
            {order.payments.map((p) => (
              <div key={p.id} className="rounded-xl bg-surface-muted p-3 text-xs">
                <div className="flex justify-between font-semibold">
                  <span>{p.gateway} ({p.methodDetail || "Prepaid"})</span>
                  <span>{p.status}</span>
                </div>
                <p className="mt-1 text-ink-subtle">Order Ref: {p.gatewayOrderId}</p>
                {p.gatewayPaymentId && <p className="text-ink-subtle">Payment Ref: {p.gatewayPaymentId}</p>}
              </div>
            ))}
          </div>
        </div>
      </div>

      <ConfirmDialog
        open={cancelOpen}
        title="Cancel this order?"
        message="If this order was already paid, a full refund will be initiated back to your original payment method."
        confirmLabel="Cancel Order"
        danger
        loading={cancelling}
        onConfirm={handleCancel}
        onClose={() => setCancelOpen(false)}
      />
    </div>
  );
}
