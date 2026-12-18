"use client";

import React, { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { MapPin, Trash2 } from "lucide-react";
import { addressSchema } from "@/schemas";
import { accountService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import type { AddressDto } from "@/types";
import { Badge, Button, EmptyState } from "@/components/common/ui";

export default function AddressesPage() {
  const { notify } = useToast();
  const [addresses, setAddresses] = useState<AddressDto[]>([]);
  const [showForm, setShowForm] = useState(false);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting },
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

  const load = () => {
    accountService.listAddresses().then(setAddresses).catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, []);

  const onSubmit = handleSubmit(async (values) => {
    try {
      await accountService.createAddress(values);
      notify("Address saved");
      reset();
      setShowForm(false);
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  });

  const handleDelete = async (id: number) => {
    try {
      await accountService.deleteAddress(id);
      notify("Address removed", "info");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="font-serif text-2xl font-bold text-ink">Saved Addresses</h1>
        <Button onClick={() => setShowForm((v) => !v)}>
          {showForm ? "Cancel" : "Add New Address"}
        </Button>
      </div>

      {showForm && (
        <form onSubmit={onSubmit} className="grid gap-3 rounded-2xl border border-surface-border bg-white p-5 sm:grid-cols-2">
          <div>
            <label className="text-xs font-medium text-ink-muted">Label</label>
            <input {...register("label")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
          </div>
          <div>
            <label className="text-xs font-medium text-ink-muted">Full Name</label>
            <input {...register("fullName")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
            {errors.fullName && <p className="mt-1 text-xs text-rose-600">{errors.fullName.message}</p>}
          </div>
          <div>
            <label className="text-xs font-medium text-ink-muted">Phone</label>
            <input {...register("phone")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
            {errors.phone && <p className="mt-1 text-xs text-rose-600">{errors.phone.message}</p>}
          </div>
          <div>
            <label className="text-xs font-medium text-ink-muted">Postal Code</label>
            <input {...register("postalCode")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
            {errors.postalCode && <p className="mt-1 text-xs text-rose-600">{errors.postalCode.message}</p>}
          </div>
          <div className="sm:col-span-2">
            <label className="text-xs font-medium text-ink-muted">Address Line 1</label>
            <input {...register("addressLine1")} className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm" />
            {errors.addressLine1 && <p className="mt-1 text-xs text-rose-600">{errors.addressLine1.message}</p>}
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
          <label className="sm:col-span-2 flex items-center gap-2 text-sm">
            <input type="checkbox" {...register("isDefault")} /> Set as default address
          </label>
          <div className="sm:col-span-2">
            <Button type="submit" loading={isSubmitting}>Save Address</Button>
          </div>
        </form>
      )}

      {addresses.length === 0 ? (
        <EmptyState
          icon={<MapPin className="h-10 w-10" />}
          title="No saved addresses"
          description="Save your shipping address for faster prepaid checkout."
        />
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {addresses.map((a) => (
            <div key={a.id} className="flex flex-col justify-between rounded-2xl border border-surface-border bg-white p-5">
              <div>
                <div className="flex items-center justify-between gap-2">
                  <span className="font-semibold text-ink">{a.label}</span>
                  {a.isDefault && <Badge tone="brand">Default</Badge>}
                </div>
                <p className="mt-2 text-sm font-medium text-ink">{a.fullName}</p>
                <p className="text-sm text-ink-muted">
                  {a.addressLine1}
                  {a.addressLine2 ? `, ${a.addressLine2}` : ""}
                </p>
                <p className="text-sm text-ink-muted">
                  {a.city}, {a.state} {a.postalCode}, {a.country}
                </p>
                <p className="mt-1 text-xs text-ink-subtle">Phone: {a.phone}</p>
              </div>
              <div className="mt-4 flex justify-end">
                <button
                  type="button"
                  onClick={() => handleDelete(a.id)}
                  className="inline-flex items-center gap-1 text-xs text-rose-600 hover:underline"
                >
                  <Trash2 className="h-3.5 w-3.5" /> Remove
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
