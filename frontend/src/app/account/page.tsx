"use client";

import React, { useEffect, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { changePasswordSchema } from "@/schemas";
import { useAuth } from "@/contexts/AuthContext";
import { useToast } from "@/contexts/ToastContext";
import { accountService } from "@/services";
import { extractErrorMessage } from "@/lib/api";
import { Badge, Button } from "@/components/common/ui";

export default function AccountProfilePage() {
  const { user, refreshUser } = useAuth();
  const { notify } = useToast();

  const [firstName, setFirstName] = useState(user?.firstName || "");
  const [lastName, setLastName] = useState(user?.lastName || "");
  const [phone, setPhone] = useState(user?.phone || "");
  const [savingProfile, setSavingProfile] = useState(false);

  useEffect(() => {
    if (user) {
      setFirstName(user.firstName || "");
      setLastName(user.lastName || "");
      setPhone(user.phone || "");
    }
  }, [user]);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors, isSubmitting: changingPwd },
  } = useForm({
    resolver: zodResolver(changePasswordSchema),
  });

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    setSavingProfile(true);
    try {
      await accountService.updateProfile({ firstName, lastName, phone });
      await refreshUser();
      notify("Profile updated");
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    } finally {
      setSavingProfile(false);
    }
  };

  const onChangePassword = handleSubmit(async (values) => {
    try {
      await accountService.changePassword({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      });
      reset();
      notify("Password changed successfully");
    } catch (err) {
      notify(extractErrorMessage(err, "Could not change password"), "error");
    }
  });

  return (
    <div className="space-y-6">
      <div className="rounded-2xl border border-surface-border bg-white p-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h1 className="font-serif text-2xl font-bold text-ink">My Profile</h1>
          <Badge tone={user?.emailVerified ? "success" : "warning"}>
            {user?.emailVerified ? "Email Verified" : "Email Unverified"}
          </Badge>
        </div>

        <form onSubmit={handleSaveProfile} className="mt-5 grid gap-4 sm:grid-cols-2">
          <div>
            <label className="text-xs font-medium text-ink-muted">First Name</label>
            <input
              required
              value={firstName}
              onChange={(e) => setFirstName(e.target.value)}
              className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
            />
          </div>
          <div>
            <label className="text-xs font-medium text-ink-muted">Last Name</label>
            <input
              required
              value={lastName}
              onChange={(e) => setLastName(e.target.value)}
              className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
            />
          </div>
          <div>
            <label className="text-xs font-medium text-ink-muted">Email</label>
            <input
              disabled
              value={user?.email || ""}
              className="mt-1 h-10 w-full rounded-lg border border-surface-border bg-surface-muted px-3 text-sm text-ink-subtle"
            />
          </div>
          <div>
            <label className="text-xs font-medium text-ink-muted">Phone</label>
            <input
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
            />
          </div>
          <div className="sm:col-span-2">
            <Button type="submit" loading={savingProfile}>Save Changes</Button>
          </div>
        </form>
      </div>

      <div className="rounded-2xl border border-surface-border bg-white p-6">
        <h2 className="text-lg font-semibold text-ink">Change Password</h2>
        <form onSubmit={onChangePassword} className="mt-4 grid gap-4 sm:grid-cols-3">
          <div>
            <label className="text-xs font-medium text-ink-muted">Current Password</label>
            <input
              type="password"
              {...register("currentPassword")}
              className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
            />
            {errors.currentPassword && (
              <p className="mt-1 text-xs text-rose-600">{errors.currentPassword.message}</p>
            )}
          </div>
          <div>
            <label className="text-xs font-medium text-ink-muted">New Password</label>
            <input
              type="password"
              {...register("newPassword")}
              className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
            />
            {errors.newPassword && (
              <p className="mt-1 text-xs text-rose-600">{errors.newPassword.message}</p>
            )}
          </div>
          <div>
            <label className="text-xs font-medium text-ink-muted">Confirm New Password</label>
            <input
              type="password"
              {...register("confirmPassword")}
              className="mt-1 h-10 w-full rounded-lg border border-surface-border px-3 text-sm"
            />
            {errors.confirmPassword && (
              <p className="mt-1 text-xs text-rose-600">{errors.confirmPassword.message}</p>
            )}
          </div>
          <div className="sm:col-span-3">
            <Button type="submit" variant="outline" loading={changingPwd}>Update Password</Button>
          </div>
        </form>
      </div>
    </div>
  );
}
