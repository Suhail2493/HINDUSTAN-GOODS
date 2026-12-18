"use client";

import React, { Suspense, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { authService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Button } from "@/components/common/ui";

function ResetPasswordContent() {
  const router = useRouter();
  const params = useSearchParams();
  const token = params.get("token") || "";
  const { notify } = useToast();

  const [newPassword, setNewPassword] = useState("");
  const [confirm, setConfirm] = useState("");
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (newPassword.length < 8) {
      notify("Password must be at least 8 characters", "error");
      return;
    }
    if (newPassword !== confirm) {
      notify("Passwords do not match", "error");
      return;
    }
    setLoading(true);
    try {
      await authService.resetPassword({ token, newPassword });
      notify("Password reset successful! Please sign in.");
      router.push("/login");
    } catch (err) {
      notify(extractErrorMessage(err, "Unable to reset password"), "error");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="mx-auto max-w-md px-4 py-14 sm:px-6">
      <div className="rounded-2xl border border-surface-border bg-white p-6 shadow-card sm:p-8">
        <h1 className="font-serif text-2xl font-bold text-ink">Set New Password</h1>
        {!token.trim() ? (
          <div className="mt-5 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            <p className="font-semibold">Missing or invalid reset token.</p>
            <p className="mt-1 text-xs">
              Please request a fresh password reset link from{" "}
              <Link href="/forgot-password" className="font-semibold underline">
                Forgot Password
              </Link>
              .
            </p>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="mt-6 space-y-4">
            <div>
              <label className="text-xs font-medium text-ink-muted">New Password</label>
              <input
                type="password"
                required
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm"
              />
            </div>
            <div>
              <label className="text-xs font-medium text-ink-muted">Confirm New Password</label>
              <input
                type="password"
                required
                value={confirm}
                onChange={(e) => setConfirm(e.target.value)}
                className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm"
              />
            </div>
            <Button type="submit" size="lg" loading={loading} className="w-full">
              Reset Password
            </Button>
          </form>
        )}
        <p className="mt-5 text-center text-sm text-ink-muted">
          <Link href="/login" className="font-semibold text-ink hover:underline">Back to Sign In</Link>
        </p>
      </div>
    </div>
  );
}

export default function ResetPasswordPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-md px-4 py-14 text-sm text-ink-muted">Loading...</div>}>
      <ResetPasswordContent />
    </Suspense>
  );
}
