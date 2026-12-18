"use client";

import React, { useEffect, useState } from "react";
import { adminService } from "@/services";
import { formatDate } from "@/lib/format";
import { Pagination } from "@/components/common/ui";
import type { PagedResponse } from "@/types";

interface AuditEntry {
  id: number;
  actorEmail?: string;
  actorRoles?: string;
  action: string;
  entityType: string;
  entityId?: string;
  detailsJson?: string;
  ipAddress?: string;
  createdAt: string;
}

export default function AdminAuditLogsPage() {
  const [data, setData] = useState<PagedResponse<AuditEntry> | null>(null);
  const [page, setPage] = useState(0);

  useEffect(() => {
    adminService
      .listAuditLogs(page)
      .then((res) => setData(res as unknown as PagedResponse<AuditEntry>))
      .catch(() => undefined);
  }, [page]);

  return (
    <div className="space-y-6">
      <h1 className="font-serif text-2xl font-bold text-ink">Admin Audit Logs</h1>

      <div className="space-y-3">
        {data?.items.map((a) => (
          <div key={a.id} className="rounded-2xl border border-surface-border bg-white p-4 text-xs sm:text-sm">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="font-semibold text-ink">
                {a.action} &bull; {a.entityType} {a.entityId ? `#${a.entityId}` : ""}
              </span>
              <span className="text-xs text-ink-subtle">{formatDate(a.createdAt)}</span>
            </div>
            <p className="mt-1 text-xs text-ink-muted">
              Actor: {a.actorEmail || "System"} {a.ipAddress ? `(${a.ipAddress})` : ""}
            </p>
            {a.detailsJson && (
              <pre className="mt-2 overflow-x-auto rounded-lg bg-surface-muted p-2 text-[11px] text-ink-muted">
                {a.detailsJson}
              </pre>
            )}
          </div>
        ))}
      </div>

      {data && <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />}
    </div>
  );
}
