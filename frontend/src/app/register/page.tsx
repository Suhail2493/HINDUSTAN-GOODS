"use client";

import React, { Suspense } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { registerSchema } from "@/schemas";
import { authService } from "@/services";
import { useAuth } from "@/contexts/AuthContext";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Button } from "@/components/common/ui";

function RegisterFormContent() {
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
    resolver: zodResolver(registerSchema),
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
      const auth = await authService.register(values);
      await setSession(auth);
      notify("Account created! Check your email to verify your address.");
      router.push(redirect || "/account");
    } catch (err) {
      const message = extractErrorMessage(err, "Could not create account");
      setSubmitError(message);
      notify(message, "error");
    }
  });

  return (
    <div className="mx-auto max-w-md px-4 py-12 sm:px-6">
      <div className="rounded-2xl border border-surface-border bg-white p-6 shadow-card sm:p-8">
        <h1 className="font-serif text-2xl font-bold text-ink">Create Account</h1>
        <p className="mt-1 text-sm text-ink-muted">Fast checkout, order tracking, and saved addresses.</p>

        <form onSubmit={onSubmit} className="mt-6 space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <label htmlFor="firstName" className="text-xs font-medium text-ink-muted">First Name</label>
              <input
                id="firstName"
                {...register("firstName")}
                className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
              />
              {errors.firstName && <p className="mt-1 text-xs text-rose-600">{errors.firstName.message}</p>}
            </div>
            <div>
              <label htmlFor="lastName" className="text-xs font-medium text-ink-muted">Last Name</label>
              <input
                id="lastName"
                {...register("lastName")}
                className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
              />
              {errors.lastName && <p className="mt-1 text-xs text-rose-600">{errors.lastName.message}</p>}
            </div>
          </div>

          <div>
            <label htmlFor="email" className="text-xs font-medium text-ink-muted">Email Address</label>
            <input
              id="email"
              type="email"
              {...register("email")}
              className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
            />
            {errors.email && <p className="mt-1 text-xs text-rose-600">{errors.email.message}</p>}
          </div>

          <div>
            <label htmlFor="phone" className="text-xs font-medium text-ink-muted">Phone (optional)</label>
            <input
              id="phone"
              {...register("phone")}
              className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
            />
            {errors.phone && <p className="mt-1 text-xs text-rose-600">{errors.phone.message}</p>}
          </div>

          <div>
            <label htmlFor="password" className="text-xs font-medium text-ink-muted">Password</label>
            <input
              id="password"
              type="password"
              {...register("password")}
              className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
            />
            {errors.password && <p className="mt-1 text-xs text-rose-600">{errors.password.message}</p>}
          </div>

          {submitError && (
            <div className="rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700">
              {submitError}
            </div>
          )}

          {slowWait && (
            <div className="rounded-xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-900">
              Connecting to the backend server — on Render&apos;s free tier, the first request can take 30–60 seconds while the server wakes up.
            </div>
          )}

          <Button type="submit" size="lg" loading={isSubmitting} className="w-full">
            {isSubmitting ? "Creating Account..." : "Create Account"}
          </Button>
        </form>

        <p className="mt-6 text-center text-sm text-ink-muted">
          Already have an account?{" "}
          <Link href="/login" className="font-semibold text-ink hover:underline">
            Sign in
          </Link>
        </p>
      </div>
    </div>
  );
}

export default function RegisterPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-md px-4 py-12 text-sm text-ink-muted">Loading...</div>}>
      <RegisterFormContent />
    </Suspense>
  );
}
