"use client";

import React, { Suspense, useEffect, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { CheckCircle2, AlertCircle } from "lucide-react";
import { authService } from "@/services";
import { extractErrorMessage } from "@/lib/api";
import { Button } from "@/components/common/ui";

function VerifyEmailContent() {
  const params = useSearchParams();
  const token = params.get("token") || "";
  const [status, setStatus] = useState<"loading" | "success" | "error">("loading");
  const [message, setMessage] = useState("");

  useEffect(() => {
    if (!token) {
      setStatus("error");
      setMessage("Verification token is missing.");
      return;
    }
    authService
      .verifyEmail(token)
      .then(() => {
        setStatus("success");
        setMessage("Your email address has been verified.");
      })
      .catch((err) => {
        setStatus("error");
        setMessage(extractErrorMessage(err, "Verification link is invalid or expired."));
      });
  }, [token]);

  return (
    <div className="mx-auto max-w-md px-4 py-16 text-center">
      <div className="rounded-2xl border border-surface-border bg-white p-8 shadow-card">
        {status === "loading" && <p className="text-sm text-ink-muted">Verifying your email...</p>}
        {status === "success" && (
          <>
            <CheckCircle2 className="mx-auto h-10 w-10 text-emerald-600" />
            <h1 className="mt-4 font-serif text-2xl font-bold">Email Verified</h1>
            <p className="mt-2 text-sm text-ink-muted">{message}</p>
            <Link href="/account" className="mt-6 block">
              <Button className="w-full">Go to My Account</Button>
            </Link>
          </>
        )}
        {status === "error" && (
          <>
            <AlertCircle className="mx-auto h-10 w-10 text-rose-600" />
            <h1 className="mt-4 font-serif text-2xl font-bold">Verification Failed</h1>
            <p className="mt-2 text-sm text-ink-muted">{message}</p>
            <Link href="/login" className="mt-6 block">
              <Button variant="outline" className="w-full">Back to Sign In</Button>
            </Link>
          </>
        )}
      </div>
    </div>
  );
}

export default function VerifyEmailPage() {
  return (
    <Suspense fallback={<div className="mx-auto max-w-md px-4 py-16 text-sm text-ink-muted">Loading...</div>}>
      <VerifyEmailContent />
    </Suspense>
  );
}
