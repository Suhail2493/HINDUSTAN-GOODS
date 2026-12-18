"use client";

import React, { useState } from "react";
import Link from "next/link";
import { authService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Button } from "@/components/common/ui";

export default function ForgotPasswordPage() {
  const { notify } = useToast();
  const [email, setEmail] = useState("");
  const [sent, setSent] = useState(false);
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setLoading(true);
    try {
      await authService.forgotPassword(email);
      setSent(true);
      notify("If an account exists, a password reset email has been sent.");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="mx-auto max-w-md px-4 py-14 sm:px-6">
      <div className="rounded-2xl border border-surface-border bg-white p-6 shadow-card sm:p-8">
        <h1 className="font-serif text-2xl font-bold text-ink">Forgot Password</h1>
        <p className="mt-1 text-sm text-ink-muted">
          Enter your registered email and we&apos;ll send a reset link.
        </p>

        {sent ? (
          <div className="mt-6 rounded-xl bg-emerald-50 p-4 text-sm text-emerald-800">
            Check your inbox for password reset instructions.
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="mt-6 space-y-4">
            <div>
              <label htmlFor="reset-email" className="text-xs font-medium text-ink-muted">Email</label>
              <input
                id="reset-email"
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm"
              />
            </div>
            <Button type="submit" size="lg" loading={loading} className="w-full">
              Send Reset Link
            </Button>
          </form>
        )}

        <p className="mt-6 text-center text-sm text-ink-muted">
          <Link href="/login" className="font-semibold text-ink hover:underline">
            Back to Sign In
          </Link>
        </p>
      </div>
    </div>
  );
}
