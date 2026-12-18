"use client";

import React, { Suspense, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { AlertTriangle, CheckCircle2, CreditCard, Lock, MapPin, RefreshCw, ShieldCheck, ShoppingBag } from "lucide-react";
import { addressSchema } from "@/schemas";
import { useAuth } from "@/contexts/AuthContext";
import { useCart } from "@/contexts/CartContext";
import { useToast } from "@/contexts/ToastContext";
import { accountService, catalogService, checkoutService } from "@/services";
import { extractErrorMessage } from "@/lib/api";
import { formatCurrency } from "@/lib/format";
import type { AddressDto, CheckoutOrderResponse, OrderDetailDto, ProductDetailDto } from "@/types";
import { Button } from "@/components/common/ui";

declare global {
  interface Window {
    Razorpay?: new (options: Record<string, unknown>) => {
      open: () => void;
      on: (event: string, cb: (res: { error?: { code?: string; description?: string } }) => void) => void;
    };
  }
}

function CheckoutContent() {
  const searchParams = useSearchParams();
  const { user, loading: authLoading } = useAuth();
  const { cart, refreshCart, applyCoupon } = useCart();
  const { notify } = useToast();

  const buyNowProductId = searchParams.get("buyNowProductId");
  const buyNowVariantId = searchParams.get("buyNowVariantId");
  const buyNowQty = Number(searchParams.get("qty") || "1");

  const [buyNowProduct, setBuyNowProduct] = useState<ProductDetailDto | null>(null);
  const [addresses, setAddresses] = useState<AddressDto[]>([]);
  const [selectedAddressId, setSelectedAddressId] = useState<number | "new">("new");
  const [step, setStep] = useState<1 | 2 | 3>(1);
  const [couponCode, setCouponCode] = useState("");
  const [shippingConfig, setShippingConfig] = useState<{ flatRate: number; freeShippingThreshold: number }>({
    flatRate: 99,
    freeShippingThreshold: 1499,
  });
  const [notes, setNotes] = useState("");
  const [creatingOrder, setCreatingOrder] = useState(false);
  const [pendingCheckout, setPendingCheckout] = useState<CheckoutOrderResponse | null>(null);
  const [confirmedOrder, setConfirmedOrder] = useState<OrderDetailDto | null>(null);
  const [paymentError, setPaymentError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    getValues,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(addressSchema),
    defaultValues: {
      label: "Home",
      fullName: "",
      phone: "",
      addressLine1: "",
      addressLine2: "",
      city: "",
      state: "",
      postalCode: "",
      country: "India",
      isDefault: true,
    },
  });

  useEffect(() => {
    catalogService.getShippingConfig().then(setShippingConfig).catch(() => undefined);
    if (buyNowProductId) {
      catalogService
        .listProducts({ size: 50 })
        .then((res) => {
          const match = res.items.find((i) => i.id === Number(buyNowProductId));
          if (match) {
            return catalogService.getProductBySlug(match.slug).then(setBuyNowProduct);
          }
        })
        .catch(() => undefined);
    }
  }, [buyNowProductId]);

  useEffect(() => {
    if (!user) return;
    const pendingKey = `hg_pending_checkout_${user.id}`;
    try {
      const saved = sessionStorage.getItem(pendingKey);
      if (saved) {
        const parsed = JSON.parse(saved) as CheckoutOrderResponse;
        if (parsed?.orderNumber) {
          setPendingCheckout(parsed);
          setStep(3);
        }
      }
    } catch {
      // ignore storage errors
    }
    accountService
      .listAddresses()
      .then((list) => {
        setAddresses(list);
        const def = list.find((a) => a.isDefault) || list[0];
        if (def) setSelectedAddressId(def.id);
      })
      .catch(() => undefined);
  }, [user]);

  const openRazorpayModal = (checkoutData: CheckoutOrderResponse) => {
    if (!window.Razorpay) {
      setPaymentError("Razorpay Checkout script is still loading. Please try again in a moment.");
      return;
    }
    setPaymentError(null);
    const rzp = new window.Razorpay({
      key: checkoutData.razorpayKeyId || process.env.NEXT_PUBLIC_RAZORPAY_KEY_ID,
      amount: checkoutData.amountPaise,
      currency: checkoutData.currency,
      name: process.env.NEXT_PUBLIC_STORE_NAME || "Hindustan Goods",
      description: `Prepaid Order #${checkoutData.orderNumber}`,
      order_id: checkoutData.razorpayOrderId,
      prefill: {
        name: checkoutData.customerName,
        email: checkoutData.customerEmail,
        contact: checkoutData.customerPhone,
      },
      theme: { color: "#111315" },
      handler: async (response: {
        razorpay_order_id: string;
        razorpay_payment_id: string;
        razorpay_signature: string;
      }) => {
        try {
          const order = await checkoutService.verifyPayment({
            orderNumber: checkoutData.orderNumber,
            razorpayOrderId: response.razorpay_order_id,
            razorpayPaymentId: response.razorpay_payment_id,
            razorpaySignature: response.razorpay_signature,
          });
          setConfirmedOrder(order);
          setPendingCheckout(null);
          if (user) {
            try {
              sessionStorage.removeItem(`hg_pending_checkout_${user.id}`);
            } catch {
              // ignore
            }
          }
          await refreshCart();
          notify("Payment verified! Order confirmed.");
        } catch (err) {
          setPaymentError(extractErrorMessage(err, "Payment verification failed."));
        }
      },
      modal: {
        ondismiss: () => {
          setPaymentError("Payment window closed before completion. You can retry safely below.");
        },
      },
    });

    rzp.on("payment.failed", async (resp) => {
      const desc = resp.error?.description || "Payment was declined";
      setPaymentError(desc);
      try {
        await checkoutService.failPayment({
          orderNumber: checkoutData.orderNumber,
          razorpayOrderId: checkoutData.razorpayOrderId,
          failureCode: resp.error?.code,
          failureDescription: desc,
        });
      } catch {
        // ignore secondary failure log error
      }
    });

    rzp.open();
  };

  const handlePlaceAndPay = async () => {
    setCreatingOrder(true);
    setPaymentError(null);
    try {
      let payload: Record<string, unknown> = {
        couponCode: couponCode.trim() || cart?.appliedCouponCode || undefined,
        customerNotes: notes.trim() || undefined,
      };
      if (selectedAddressId !== "new") {
        payload.addressId = selectedAddressId;
      } else {
        const addr = getValues();
        payload = { ...payload, ...addr };
      }
      if (buyNowProductId) {
        payload.buyNowItem = {
          productId: Number(buyNowProductId),
          variantId: buyNowVariantId ? Number(buyNowVariantId) : null,
          quantity: buyNowQty,
        };
      }

      const res = await checkoutService.createOrder(payload);
      setPendingCheckout(res);
      if (user) {
        try {
          sessionStorage.setItem(`hg_pending_checkout_${user.id}`, JSON.stringify(res));
        } catch {
          // ignore
        }
      }
      openRazorpayModal(res);
    } catch (err) {
      notify(extractErrorMessage(err, "Could not initiate prepaid checkout"), "error");
    } finally {
      setCreatingOrder(false);
    }
  };

  const handleRetryPayment = async () => {
    if (!pendingCheckout) return;
    setCreatingOrder(true);
    try {
      const refreshed = await checkoutService.retryPayment(pendingCheckout.orderNumber);
      setPendingCheckout(refreshed);
      if (user) {
        try {
          sessionStorage.setItem(`hg_pending_checkout_${user.id}`, JSON.stringify(refreshed));
        } catch {
          // ignore
        }
      }
      openRazorpayModal(refreshed);
    } catch (err) {
      setPaymentError(extractErrorMessage(err, "Could not retry payment"));
    } finally {
      setCreatingOrder(false);
    }
  };

  if (authLoading) {
    return <div className="mx-auto max-w-4xl px-4 py-12 text-sm text-ink-muted">Loading checkout...</div>;
  }

  if (!user) {
    return (
      <div className="mx-auto max-w-lg px-4 py-14 text-center">
        <Lock className="mx-auto h-10 w-10 text-brand-600" />
        <h1 className="mt-4 font-serif text-2xl font-bold text-ink">Sign in to complete checkout</h1>
        <p className="mt-2 text-sm text-ink-muted">
          Your cart items will automatically sync to your account once you sign in.
        </p>
        <div className="mt-6 flex justify-center gap-3">
          <Link href="/login?redirect=/checkout">
            <Button>Sign In</Button>
          </Link>
          <Link href="/register?redirect=/checkout">
            <Button variant="outline">Create Account</Button>
          </Link>
        </div>
      </div>
    );
  }

  if (confirmedOrder) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-12 sm:px-6">
        <div className="rounded-3xl border border-emerald-200 bg-white p-6 text-center shadow-card sm:p-10">
          <CheckCircle2 className="mx-auto h-12 w-12 text-emerald-600" />
          <h1 className="mt-4 font-serif text-2xl font-bold text-ink sm:text-3xl">
            Prepaid Order Confirmed!
          </h1>
          <p className="mt-2 text-sm text-ink-muted">
            Order <strong className="text-ink">#{confirmedOrder.orderNumber}</strong> is paid and confirmed.
          </p>
          <div className="mt-6 rounded-2xl bg-surface-muted p-4 text-left text-sm">
            <div className="flex justify-between">
              <span className="text-ink-muted">Payment Status</span>
              <span className="font-semibold text-emerald-700">{confirmedOrder.paymentStatus}</span>
            </div>
            <div className="mt-2 flex justify-between">
              <span className="text-ink-muted">Total Paid</span>
              <span className="font-bold text-ink">{formatCurrency(confirmedOrder.totalAmount)}</span>
            </div>
            <div className="mt-2 flex justify-between">
              <span className="text-ink-muted">Shipping To</span>
              <span className="text-right text-ink">
                {confirmedOrder.shippingFullName}, {confirmedOrder.shippingCity}
              </span>
            </div>
          </div>
          <div className="mt-6 flex flex-col justify-center gap-3 sm:flex-row">
            <Link href={`/account/orders/${confirmedOrder.orderNumber}`}>
              <Button className="w-full sm:w-auto">Track Order</Button>
            </Link>
            <Link href="/products">
              <Button variant="outline" className="w-full sm:w-auto">Continue Shopping</Button>
            </Link>
          </div>
        </div>
      </div>
    );
  }

  if (!buyNowProductId && !pendingCheckout && (!cart || cart.items.length === 0)) {
    return (
      <div className="mx-auto max-w-lg px-4 py-14 text-center">
        <ShoppingBag className="mx-auto h-10 w-10 text-brand-600" />
        <h1 className="mt-4 font-serif text-2xl font-bold text-ink">Your shopping bag is empty</h1>
        <p className="mt-2 text-sm text-ink-muted">
          Add products to your bag before proceeding to prepaid checkout.
        </p>
        <div className="mt-6 flex justify-center gap-3">
          <Link href="/products">
            <Button>Browse Products</Button>
          </Link>
          <Link href="/cart">
            <Button variant="outline">View Bag</Button>
          </Link>
        </div>
      </div>
    );
  }

  const buyNowVariant = buyNowProduct?.variants.find((v) => v.id === Number(buyNowVariantId));
  const buyNowUnit = buyNowVariant
    ? buyNowVariant.effectivePrice
    : buyNowProduct?.effectivePrice ?? 0;
  const buyNowSub = buyNowUnit * buyNowQty;
  const buyNowShip = buyNowSub >= shippingConfig.freeShippingThreshold ? 0 : shippingConfig.flatRate;

  const displayTotal = buyNowProduct ? buyNowSub + buyNowShip : cart?.totalPayable ?? 0;

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 lg:px-8">
      <h1 className="font-serif text-2xl font-bold text-ink sm:text-3xl">Secure Prepaid Checkout</h1>

      {/* Progress Stepper */}
      <div className="mt-5 flex items-center gap-2 overflow-x-auto pb-2 text-xs font-semibold sm:text-sm">
        {[
          { id: 1, label: "1. Delivery Address" },
          { id: 2, label: "2. Review & Coupon" },
          { id: 3, label: "3. Prepaid Payment" },
        ].map((s) => (
          <button
            key={s.id}
            type="button"
            disabled={s.id > step}
            onClick={() => {
              if (s.id < step) setStep(s.id as 1 | 2 | 3);
            }}
            className={`shrink-0 rounded-full px-4 py-1.5 transition ${
              step === s.id
                ? "bg-ink text-white"
                : step > s.id
                ? "bg-emerald-50 text-emerald-700"
                : "bg-surface-muted text-ink-muted"
            }`}
          >
            {s.label}
          </button>
        ))}
      </div>

      <div className="mt-6 grid gap-8 lg:grid-cols-12">
        <div className="space-y-6 lg:col-span-7">
          {step === 1 && (
            <section className="rounded-2xl border border-surface-border bg-white p-5 sm:p-6">
              <h2 className="flex items-center gap-2 text-lg font-semibold text-ink">
                <MapPin className="h-5 w-5 text-brand-600" /> Delivery Address
              </h2>

              {addresses.length > 0 && (
                <div className="mt-4 space-y-2.5">
                  {addresses.map((a) => (
                    <label
                      key={a.id}
                      className={`flex cursor-pointer items-start gap-3 rounded-xl border p-3.5 transition ${
                        selectedAddressId === a.id ? "border-ink bg-brand-50/40" : "border-surface-border"
                      }`}
                    >
                      <input
                        type="radio"
                        name="savedAddress"
                        checked={selectedAddressId === a.id}
                        onChange={() => setSelectedAddressId(a.id)}
                        className="mt-1"
                      />
                      <div className="text-sm">
                        <p className="font-semibold text-ink">
                          {a.label} — {a.fullName}
                        </p>
                        <p className="text-ink-muted">
                          {a.addressLine1}
                          {a.addressLine2 ? `, ${a.addressLine2}` : ""}, {a.city}, {a.state} {a.postalCode}
                        </p>
                        <p className="text-xs text-ink-subtle">Phone: {a.phone}</p>
                      </div>
                    </label>
                  ))}

                  <label className="flex cursor-pointer items-center gap-3 rounded-xl border border-surface-border p-3.5 text-sm font-medium">
                    <input
                      type="radio"
                      name="savedAddress"
                      checked={selectedAddressId === "new"}
                      onChange={() => setSelectedAddressId("new")}
                    />
                    Deliver to a new address
                  </label>
                </div>
              )}

              {selectedAddressId === "new" && (
                <form
                  onSubmit={handleSubmit(() => setStep(2))}
                  className="mt-4 grid gap-3 sm:grid-cols-2"
                >
                  <div className="sm:col-span-1">
                    <label className="text-xs font-medium text-ink-muted">Full Name</label>
                    <input {...register("fullName")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                    {errors.fullName && <p className="mt-1 text-xs text-rose-600">{errors.fullName.message}</p>}
                  </div>
                  <div className="sm:col-span-1">
                    <label className="text-xs font-medium text-ink-muted">Phone Number</label>
                    <input {...register("phone")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                    {errors.phone && <p className="mt-1 text-xs text-rose-600">{errors.phone.message}</p>}
                  </div>
                  <div className="sm:col-span-2">
                    <label className="text-xs font-medium text-ink-muted">Address Line 1</label>
                    <input {...register("addressLine1")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                    {errors.addressLine1 && <p className="mt-1 text-xs text-rose-600">{errors.addressLine1.message}</p>}
                  </div>
                  <div className="sm:col-span-2">
                    <label className="text-xs font-medium text-ink-muted">Address Line 2 (optional)</label>
                    <input {...register("addressLine2")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                  </div>
                  <div>
                    <label className="text-xs font-medium text-ink-muted">City</label>
                    <input {...register("city")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                    {errors.city && <p className="mt-1 text-xs text-rose-600">{errors.city.message}</p>}
                  </div>
                  <div>
                    <label className="text-xs font-medium text-ink-muted">State</label>
                    <input {...register("state")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                    {errors.state && <p className="mt-1 text-xs text-rose-600">{errors.state.message}</p>}
                  </div>
                  <div>
                    <label className="text-xs font-medium text-ink-muted">Postal Code</label>
                    <input {...register("postalCode")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                    {errors.postalCode && <p className="mt-1 text-xs text-rose-600">{errors.postalCode.message}</p>}
                  </div>
                  <div>
                    <label className="text-xs font-medium text-ink-muted">Country</label>
                    <input {...register("country")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
                  </div>
                  <div className="sm:col-span-2 mt-2">
                    <Button type="submit" className="w-full sm:w-auto">Continue to Review</Button>
                  </div>
                </form>
              )}

              {selectedAddressId !== "new" && (
                <div className="mt-5">
                  <Button onClick={() => setStep(2)}>Continue to Review</Button>
                </div>
              )}
            </section>
          )}

          {step === 2 && (
            <section className="rounded-2xl border border-surface-border bg-white p-5 sm:p-6">
              <h2 className="text-lg font-semibold text-ink">Order Summary &amp; Coupon</h2>

              <div className="mt-4 space-y-3">
                {buyNowProduct ? (
                  <div className="flex items-center justify-between border-b border-surface-border pb-3 text-sm">
                    <div>
                      <p className="font-semibold text-ink">{buyNowProduct.name}</p>
                      <p className="text-xs text-ink-subtle">
                        Qty: {buyNowQty}
                        {buyNowVariant ? ` • ${buyNowVariant.variantName}` : ""}
                      </p>
                    </div>
                    <span className="font-semibold">{formatCurrency(buyNowSub)}</span>
                  </div>
                ) : (
                  cart?.items.map((item) => (
                    <div key={item.id} className="flex items-center justify-between border-b border-surface-border pb-3 text-sm">
                      <div>
                        <p className="font-semibold text-ink">{item.productName}</p>
                        <p className="text-xs text-ink-subtle">
                          Qty: {item.quantity} {item.variantName ? `• ${item.variantName}` : ""}
                        </p>
                      </div>
                      <span className="font-semibold">{formatCurrency(item.lineTotal)}</span>
                    </div>
                  ))
                )}
              </div>

              {!buyNowProduct && (
                <div className="mt-4 flex gap-2">
                  <input
                    type="text"
                    value={couponCode}
                    onChange={(e) => setCouponCode(e.target.value)}
                    placeholder={cart?.appliedCouponCode || "Enter coupon code"}
                    className="h-10 flex-1 rounded-lg border border-surface-border px-3 text-sm uppercase"
                  />
                  <Button variant="outline" size="sm" onClick={() => applyCoupon(couponCode)}>
                    Apply Coupon
                  </Button>
                </div>
              )}

              <div className="mt-4">
                <label className="text-xs font-medium text-ink-muted">Order Notes (optional)</label>
                <textarea
                  rows={2}
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  placeholder="Delivery gate code or instructions..."
                  className="mt-1 w-full rounded-lg border border-surface-border p-2.5 text-sm"
                />
              </div>

              <div className="mt-5 flex gap-3">
                <Button variant="outline" onClick={() => setStep(1)}>Back</Button>
                <Button onClick={() => setStep(3)}>Continue to Prepaid Payment</Button>
              </div>
            </section>
          )}

          {step === 3 && (
            <section className="rounded-2xl border border-surface-border bg-white p-5 sm:p-6">
              <h2 className="flex items-center gap-2 text-lg font-semibold text-ink">
                <CreditCard className="h-5 w-5 text-brand-600" /> Prepaid Payment (Razorpay)
              </h2>
              <p className="mt-2 text-sm text-ink-muted">
                This platform accepts <strong>prepaid online payments exclusively</strong>. Select UPI, Credit/Debit Card, NetBanking, or Wallet inside the encrypted Razorpay checkout window.
              </p>

              <div className="mt-4 rounded-xl border border-brand-200 bg-brand-50 p-4 text-xs text-brand-950">
                <p className="font-semibold">Prepaid-Only Verification Policy</p>
                <p className="mt-1">
                  Orders are confirmed only after trusted server-side Razorpay signature verification. Cash on Delivery is not available.
                </p>
              </div>

              {paymentError && (
                <div className="mt-4 flex items-start gap-2 rounded-xl border border-rose-200 bg-rose-50 p-3.5 text-sm text-rose-800">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
                  <span>{paymentError}</span>
                </div>
              )}

              <div className="mt-6 flex flex-wrap gap-3">
                <Button variant="outline" onClick={() => setStep(2)}>Back</Button>
                {!pendingCheckout ? (
                  <Button size="lg" loading={creatingOrder} onClick={handlePlaceAndPay}>
                    Pay {formatCurrency(displayTotal)} via Razorpay
                  </Button>
                ) : (
                  <Button size="lg" loading={creatingOrder} onClick={handleRetryPayment}>
                    <RefreshCw className="h-4 w-4" />
                    Retry Payment for #{pendingCheckout.orderNumber}
                  </Button>
                )}
              </div>
            </section>
          )}
        </div>

        {/* Right Price Breakdown */}
        <aside className="h-fit rounded-2xl border border-surface-border bg-white p-5 lg:col-span-5">
          <h2 className="font-serif text-lg font-bold text-ink">Price Breakdown</h2>
          {buyNowProduct ? (
            <dl className="mt-4 space-y-2.5 text-sm">
              <div className="flex justify-between">
                <dt className="text-ink-muted">Item Subtotal</dt>
                <dd>{formatCurrency(buyNowSub)}</dd>
              </div>
              <div className="flex justify-between">
                <dt className="text-ink-muted">Delivery Charges</dt>
                <dd>{buyNowShip === 0 ? "FREE" : formatCurrency(buyNowShip)}</dd>
              </div>
              <div className="flex justify-between border-t border-surface-border pt-3 text-base font-bold text-ink">
                <dt>Total Payable</dt>
                <dd>{formatCurrency(displayTotal)}</dd>
              </div>
            </dl>
          ) : cart ? (
            <dl className="mt-4 space-y-2.5 text-sm">
              <div className="flex justify-between">
                <dt className="text-ink-muted">Bag Subtotal</dt>
                <dd>{formatCurrency(cart.regularSubtotal)}</dd>
              </div>
              {cart.productDiscount > 0 && (
                <div className="flex justify-between text-emerald-700">
                  <dt>Product Discount</dt>
                  <dd>-{formatCurrency(cart.productDiscount)}</dd>
                </div>
              )}
              {cart.couponDiscount > 0 && (
                <div className="flex justify-between text-emerald-700">
                  <dt>Coupon ({cart.appliedCouponCode})</dt>
                  <dd>-{formatCurrency(cart.couponDiscount)}</dd>
                </div>
              )}
              <div className="flex justify-between">
                <dt className="text-ink-muted">Shipping</dt>
                <dd>{cart.shippingAmount === 0 ? "FREE" : formatCurrency(cart.shippingAmount)}</dd>
              </div>
              <div className="flex justify-between text-xs text-ink-subtle">
                <dt>Included Tax</dt>
                <dd>{formatCurrency(cart.includedTaxAmount)}</dd>
              </div>
              <div className="flex justify-between border-t border-surface-border pt-3 text-base font-bold text-ink">
                <dt>Final Payable Amount</dt>
                <dd>{formatCurrency(cart.totalPayable)}</dd>
              </div>
            </dl>
          ) : null}

          <div className="mt-5 flex items-center gap-2 text-xs text-ink-muted">
            <ShieldCheck className="h-4 w-4 shrink-0 text-emerald-600" />
            <span>Prices &amp; inventory verified in real time by the backend.</span>
          </div>
        </aside>
      </div>
    </div>
  );
}

export default function CheckoutPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-6xl px-4 py-12 text-sm text-ink-muted">Loading checkout...</div>}>
      <CheckoutContent />
    </Suspense>
  );
}
