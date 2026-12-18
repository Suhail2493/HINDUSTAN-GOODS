"use client";

import React, { useEffect, useState } from "react";
import { adminService } from "@/services";
import { useAuth } from "@/contexts/AuthContext";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import { formatDate } from "@/lib/format";
import type { PagedResponse, RoleName, UserDto } from "@/types";
import { Badge, Button, Pagination } from "@/components/common/ui";

const ALL_ROLES: RoleName[] = [
  "CUSTOMER",
  "ADMIN",
  "INVENTORY_MANAGER",
  "ORDER_MANAGER",
  "CUSTOMER_SUPPORT",
  "SUPER_ADMIN",
];

export default function AdminCustomersPage() {
  const { user: currentUser } = useAuth();
  const { notify } = useToast();
  const [data, setData] = useState<PagedResponse<UserDto> | null>(null);
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);

  const isSuperAdmin = currentUser?.roles.includes("SUPER_ADMIN");

  const load = () => {
    adminService.listCustomers(q, page).then(setData).catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, [q, page]);

  const toggleEnabled = async (u: UserDto) => {
    try {
      await adminService.toggleCustomerStatus(u.id, !u.enabled);
      notify(u.enabled ? "Account disabled" : "Account enabled");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const assignRole = async (u: UserDto, role: RoleName) => {
    try {
      const nextRoles = u.roles.includes(role)
        ? u.roles.filter((r) => r !== role)
        : [...u.roles, role];
      await adminService.updateCustomerRoles(u.id, nextRoles);
      notify("Roles updated");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">Customers &amp; Access Roles</h1>

      <input
        type="search"
        value={q}
        onChange={(e) => {
          setPage(0);
          setQ(e.target.value);
        }}
        placeholder="Search by name, email, or phone..."
        className="h-10 w-full max-w-md rounded-xl border border-surface-border bg-white px-3 text-sm"
      />

      <div className="grid gap-4 md:grid-cols-2">
        {data?.items.map((u) => (
          <div key={u.id} className="rounded-2xl border border-surface-border bg-white p-5 text-sm">
            <div className="flex flex-wrap items-start justify-between gap-2">
              <div>
                <p className="font-semibold text-ink">{u.firstName} {u.lastName}</p>
                <p className="text-xs text-ink-muted">{u.email} {u.phone ? `• ${u.phone}` : ""}</p>
                <p className="mt-1 text-xs text-ink-subtle">Joined {formatDate(u.createdAt)}</p>
              </div>
              <Badge tone={u.enabled ? "success" : "danger"}>{u.enabled ? "Active" : "Disabled"}</Badge>
            </div>

            <div className="mt-3 flex flex-wrap gap-1.5">
              {u.roles.map((r) => (
                <Badge key={r} tone="brand">{r}</Badge>
              ))}
            </div>

            <div className="mt-4 flex flex-wrap items-center justify-between gap-2 border-t border-surface-border pt-3">
              <Button size="sm" variant="outline" onClick={() => toggleEnabled(u)}>
                {u.enabled ? "Disable Account" : "Enable Account"}
              </Button>

              {isSuperAdmin && (
                <select
                  value=""
                  onChange={(e) => {
                    if (e.target.value) assignRole(u, e.target.value as RoleName);
                  }}
                  className="h-9 rounded-lg border border-surface-border bg-white px-2 text-xs"
                  aria-label="Toggle role"
                >
                  <option value="">Toggle Role...</option>
                  {ALL_ROLES.map((r) => (
                    <option key={r} value={r}>
                      {u.roles.includes(r) ? `Remove ${r}` : `Add ${r}`}
                    </option>
                  ))}
                </select>
              )}
            </div>
          </div>
        ))}
      </div>

      {data && <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />}
    </div>
  );
}
