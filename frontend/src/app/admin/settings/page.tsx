"use client";

import React, { useEffect, useState } from "react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Badge, Button } from "@/components/common/ui";

export default function AdminSettingsPage() {
  const { notify } = useToast();
  const [settings, setSettings] = useState<Record<string, string>>({});
  const [status, setStatus] = useState({
    razorpayConfigured: false,
    gcsConfigured: false,
    smtpEnabled: false,
    paymentMode: "PREPAID_ONLY",
  });
  const [saving, setSaving] = useState(false);

  const load = () => {
    adminService
      .getSettings()
      .then((res) => {
        setSettings(res.settings);
        setStatus({
          razorpayConfigured: res.razorpayConfigured,
          gcsConfigured: res.gcsConfigured,
          smtpEnabled: res.smtpEnabled,
          paymentMode: res.paymentMode,
        });
      })
      .catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, []);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await adminService.updateSettings(settings);
      notify("Store settings saved");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    } finally {
      setSaving(false);
    }
  };

  const handleLogoUpload = async (file: File) => {
    try {
      const res = await adminService.uploadLogo(file);
      setSettings((s) => ({ ...s, "store.logo_url": res.logoUrl }));
      notify("Store logo uploaded to GCS");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const fields = [
    { key: "store.name", label: "Store Name" },
    { key: "store.tagline", label: "Tagline" },
    { key: "store.support_email", label: "Support Email" },
    { key: "store.support_phone", label: "Support Phone" },
    { key: "store.address", label: "Business Address" },
    { key: "tax.default_rate_percent", label: "Default Tax Rate (%)" },
    { key: "social.instagram", label: "Instagram URL" },
    { key: "social.twitter", label: "X / Twitter URL" },
    { key: "policy.shipping", label: "Shipping Policy" },
    { key: "policy.returns", label: "Return Policy" },
  ];

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">Store Settings &amp; Gateway Status</h1>

      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-xl border border-surface-border bg-white p-4 text-xs">
          <p className="text-ink-muted">Payment Mode</p>
          <Badge tone="brand" className="mt-1">{status.paymentMode}</Badge>
        </div>
        <div className="rounded-xl border border-surface-border bg-white p-4 text-xs">
          <p className="text-ink-muted">Razorpay Gateway</p>
          <Badge tone={status.razorpayConfigured ? "success" : "warning"} className="mt-1">
            {status.razorpayConfigured ? "Configured (Env)" : "Missing Keys"}
          </Badge>
        </div>
        <div className="rounded-xl border border-surface-border bg-white p-4 text-xs">
          <p className="text-ink-muted">Google Cloud Storage</p>
          <Badge tone={status.gcsConfigured ? "success" : "warning"} className="mt-1">
            {status.gcsConfigured ? "Configured (Env)" : "Missing Bucket"}
          </Badge>
        </div>
        <div className="rounded-xl border border-surface-border bg-white p-4 text-xs">
          <p className="text-ink-muted">SMTP Notifications</p>
          <Badge tone={status.smtpEnabled ? "success" : "neutral"} className="mt-1">
            {status.smtpEnabled ? "Active" : "Simulated (Dev)"}
          </Badge>
        </div>
      </div>

      <div className="rounded-2xl border border-surface-border bg-white p-6">
        <div className="mb-6 flex flex-wrap items-center gap-4 border-b border-surface-border pb-5">
          {settings["store.logo_url"] ? (
            <img src={settings["store.logo_url"]} alt="Store logo" className="h-14 w-14 rounded-xl object-contain" />
          ) : (
            <div className="flex h-14 w-14 items-center justify-center rounded-xl bg-ink font-serif text-xl font-bold text-white">H</div>
          )}
          <div>
            <p className="text-sm font-semibold text-ink">Store Logo (GCS)</p>
            <input
              type="file"
              accept="image/*"
              onChange={(e) => {
                const f = e.target.files?.[0];
                if (f) handleLogoUpload(f);
              }}
              className="mt-1 text-xs"
            />
          </div>
        </div>

        <form onSubmit={handleSave} className="grid gap-4 sm:grid-cols-2">
          {fields.map((f) => (
            <div key={f.key}>
              <label className="text-xs font-medium text-ink-muted">{f.label}</label>
              <input
                value={settings[f.key] || ""}
                onChange={(e) => setSettings((prev) => ({ ...prev, [f.key]: e.target.value }))}
                className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
              />
            </div>
          ))}
          <div className="sm:col-span-2">
            <Button type="submit" loading={saving}>Save Settings</Button>
          </div>
        </form>
      </div>
    </div>
  );
}
