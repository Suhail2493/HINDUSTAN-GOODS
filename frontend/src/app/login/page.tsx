"use client";

import React, { Suspense } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { loginSchema } from "@/schemas";
import { authService } from "@/services";
import { useAuth } from "@/contexts/AuthContext";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { getAdminAccess } from "@/lib/format";
import { Button } from "@/components/common/ui";

function LoginFormContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const redirect = searchParams.get("redirect");
  const { setSession } = useAuth();
  const { notify } = useToast();
  const [submitError, setSubmitError] = React.useState<string | null>(null);
  const [slowWait, setSlowWait] = React.useState(false);

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
  });

  React.useEffect(() => {
    if (!isSubmitting) {
      setSlowWait(false);
      return;
    }
    const timer = setTimeout(() => setSlowWait(true), 3000);
    return () => clearTimeout(timer);
  }, [isSubmitting]);

  const onSubmit = handleSubmit(async (values) => {
    setSubmitError(null);
    try {
      const auth = await authService.login(values);
      await setSession(auth);
      notify(`Welcome back, ${auth.user.firstName}!`);
      if (redirect) {
        router.push(redirect);
      } else if (getAdminAccess(auth.user.roles)) {
        router.push("/admin");
      } else {
        router.push("/account");
      }
    } catch (err) {
      const message = extractErrorMessage(err, "Invalid email or password");
      setSubmitError(message);
      notify(message, "error");
    }
  });

  return (
    <div className="mx-auto max-w-md px-4 py-14 sm:px-6">
      <div className="rounded-2xl border border-surface-border bg-white p-6 shadow-card sm:p-8">
        <h1 className="font-serif text-2xl font-bold text-ink">Sign In</h1>
        <p className="mt-1 text-sm text-ink-muted">Access your orders, addresses, and wishlist.</p>

        <form onSubmit={onSubmit} className="mt-6 space-y-4">
          <div>
            <label htmlFor="email" className="text-xs font-medium text-ink-muted">Email Address</label>
            <input
              id="email"
              type="email"
              autoComplete="email"
              {...register("email")}
              className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
            />
            {errors.email && <p className="mt-1 text-xs text-rose-600">{errors.email.message}</p>}
          </div>

          <div>
            <div className="flex items-center justify-between">
              <label htmlFor="password" className="text-xs font-medium text-ink-muted">Password</label>
              <Link href="/forgot-password" className="text-xs font-medium text-brand-700 hover:underline">
                Forgot password?
              </Link>
            </div>
            <input
              id="password"
              type="password"
              autoComplete="current-password"
              {...register("password")}
              className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
            />
            {errors.password && <p className="mt-1 text-xs text-rose-600">{errors.password.message}</p>}
          </div>

          {submitError && (
            <div
              role="alert"
              className="rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700"
            >
              {submitError}
            </div>
          )}

          {slowWait && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-900">
              Connecting to the backend server — on Render&apos;s free tier, the first request can take 30–60 seconds while the server wakes up.
            </div>
          )}

          <Button type="submit" size="lg" loading={isSubmitting} className="w-full">
            {isSubmitting ? "Signing In..." : "Sign In"}
          </Button>
        </form>

        <p className="mt-6 text-center text-sm text-ink-muted">
          New to Hindustan Goods?{" "}
          <Link href="/register" className="font-semibold text-ink hover:underline">
            Create an account
          </Link>
        </p>
      </div>
    </div>
  );
}

export default function LoginPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-md px-4 py-14 text-sm text-ink-muted">Loading...</div>}>
      <LoginFormContent />
    </Suspense>
  );
}
