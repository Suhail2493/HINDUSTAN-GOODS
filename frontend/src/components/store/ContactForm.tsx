"use client";

import React, { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { CheckCircle2, Send } from "lucide-react";
import { contactSchema } from "@/schemas";
import { catalogService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { Button } from "@/components/common/ui";

export function ContactForm() {
  const { notify } = useToast();
  const [submitted, setSubmitted] = useState(false);
  const [serverError, setServerError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(contactSchema),
    defaultValues: {
      name: "",
      email: "",
      phone: "",
      subject: "",
      message: "",
      website: "",
    },
  });

  const onSubmit = handleSubmit(async (values) => {
    setServerError(null);
    try {
      await catalogService.submitContact(values);
      setSubmitted(true);
      reset();
      notify("Message sent! Our support team will reply soon.");
    } catch (err) {
      const msg = extractErrorMessage(err, "Unable to send your message right now");
      setServerError(msg);
      notify(msg, "error");
    }
  });

  return (
    <div className="rounded-2xl border border-surface-border bg-white p-6 shadow-card sm:p-8">
      <h2 className="font-serif text-xl font-bold text-ink">Send Us a Message</h2>
      <p className="mt-1 text-sm text-ink-muted">
        Have a question about an order, product, or bulk inquiry? Fill out the form below.
      </p>

      {submitted && (
        <div
          role="status"
          className="mt-5 flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-900"
        >
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
          <div>
            <p className="font-semibold">Thank you for contacting Hindustan Goods!</p>
            <p className="mt-0.5 text-xs text-emerald-800">
              Your inquiry has been logged and our support team will reach back within 24 hours.
            </p>
          </div>
        </div>
      )}

      {serverError && (
        <div
          role="alert"
          className="mt-5 rounded-xl border border-rose-200 bg-rose-50 p-3.5 text-sm text-rose-800"
        >
          {serverError}
        </div>
      )}

      <form onSubmit={onSubmit} noValidate className="mt-6 grid gap-4 sm:grid-cols-2">
        {/* Honeypot anti-spam field (hidden from human users) */}
        <div className="hidden" aria-hidden="true">
          <label htmlFor="contact-website">Website</label>
          <input id="contact-website" tabIndex={-1} autoComplete="off" {...register("website")} />
        </div>

        <div>
          <label htmlFor="contact-name" className="text-xs font-medium text-ink-muted">
            Full Name *
          </label>
          <input
            id="contact-name"
            type="text"
            {...register("name")}
            placeholder="Your full name"
            className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
          />
          {errors.name && <p className="mt-1 text-xs text-rose-600">{errors.name.message}</p>}
        </div>

        <div>
          <label htmlFor="contact-email" className="text-xs font-medium text-ink-muted">
            Email Address *
          </label>
          <input
            id="contact-email"
            type="email"
            {...register("email")}
            placeholder="you@example.com"
            className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
          />
          {errors.email && <p className="mt-1 text-xs text-rose-600">{errors.email.message}</p>}
        </div>

        <div>
          <label htmlFor="contact-phone" className="text-xs font-medium text-ink-muted">
            Phone Number *
          </label>
          <input
            id="contact-phone"
            type="tel"
            {...register("phone")}
            placeholder="+91 98765 43210"
            className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
          />
          {errors.phone && <p className="mt-1 text-xs text-rose-600">{errors.phone.message}</p>}
        </div>

        <div>
          <label htmlFor="contact-subject" className="text-xs font-medium text-ink-muted">
            Subject *
          </label>
          <input
            id="contact-subject"
            type="text"
            {...register("subject")}
            placeholder="Order help, product query, feedback..."
            className="mt-1 h-11 w-full rounded-xl border border-surface-border px-3 text-sm focus:border-ink focus:outline-none"
          />
          {errors.subject && <p className="mt-1 text-xs text-rose-600">{errors.subject.message}</p>}
        </div>

        <div className="sm:col-span-2">
          <label htmlFor="contact-message" className="text-xs font-medium text-ink-muted">
            Message *
          </label>
          <textarea
            id="contact-message"
            rows={4}
            {...register("message")}
            placeholder="Tell us how we can help you..."
            className="mt-1 w-full rounded-xl border border-surface-border p-3 text-sm focus:border-ink focus:outline-none"
          />
          {errors.message && <p className="mt-1 text-xs text-rose-600">{errors.message.message}</p>}
        </div>

        <div className="sm:col-span-2">
          <Button type="submit" size="lg" loading={isSubmitting}>
            <Send className="h-4 w-4" /> Send Message
          </Button>
        </div>
      </form>
    </div>
  );
}
