"use client";

import React, { useEffect, useState } from "react";
import { Star, Trash2 } from "lucide-react";
import { adminService } from "@/services";
import { useToast } from "@/contexts/ToastContext";
import { extractErrorMessage } from "@/lib/api";
import type { PagedResponse, ReviewDto } from "@/types";
import { Badge, Button, Pagination } from "@/components/common/ui";

export default function AdminReviewsPage() {
  const { notify } = useToast();
  const [data, setData] = useState<PagedResponse<ReviewDto> | null>(null);
  const [onlyReported, setOnlyReported] = useState(false);
  const [page, setPage] = useState(0);
  const [replies, setReplies] = useState<Record<number, string>>({});

  const load = () => {
    adminService.listReviews({ onlyReported, page }).then(setData).catch(() => undefined);
  };

  useEffect(() => {
    load();
  }, [onlyReported, page]);

  const handleModerate = async (id: number, status?: string, adminReply?: string) => {
    try {
      await adminService.moderateReview(id, { status, adminReply });
      notify("Review updated");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  const handleDelete = async (id: number) => {
    try {
      await adminService.deleteReview(id);
      notify("Review deleted", "info");
      load();
    } catch (err) {
      notify(extractErrorMessage(err), "error");
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="font-serif text-2xl font-bold text-ink">Review Moderation</h1>
        <label className="flex items-center gap-2 text-sm font-medium">
          <input
            type="checkbox"
            checked={onlyReported}
            onChange={(e) => {
              setPage(0);
              setOnlyReported(e.target.checked);
            }}
          />
          Reported Reviews Only
        </label>
      </div>

      <div className="space-y-4">
        {data?.items.map((r) => (
          <div key={r.id} className="rounded-2xl border border-surface-border bg-white p-5 text-sm">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <p className="font-semibold text-ink">{r.productName}</p>
                <p className="text-xs text-ink-subtle">By {r.authorName}</p>
              </div>
              <div className="flex items-center gap-2">
                {r.reportedCount > 0 && <Badge tone="danger">Reported ({r.reportedCount})</Badge>}
                <Badge tone={r.status === "APPROVED" ? "success" : "warning"}>{r.status}</Badge>
              </div>
            </div>

            <div className="mt-2 flex gap-1 text-amber-400">
              {Array.from({ length: r.rating }).map((_, idx) => (
                <Star key={idx} className="h-4 w-4 fill-current" />
              ))}
            </div>
            <p className="mt-2 font-semibold">{r.title}</p>
            <p className="mt-1 text-ink-muted">{r.comment}</p>

            <div className="mt-4 flex flex-col gap-2 border-t border-surface-border pt-3 sm:flex-row sm:items-center">
              <input
                value={replies[r.id] ?? r.adminReply ?? ""}
                onChange={(e) => setReplies((prev) => ({ ...prev, [r.id]: e.target.value }))}
                placeholder="Write official store reply..."
                className="h-9 flex-1 rounded-lg border border-surface-border px-3 text-xs"
              />
              <div className="flex flex-wrap gap-2">
                <Button size="sm" variant="outline" onClick={() => handleModerate(r.id, undefined, replies[r.id] ?? "")}>
                  Save Reply
                </Button>
                <Button
                  size="sm"
                  variant="outline"
                  onClick={() => handleModerate(r.id, r.status === "APPROVED" ? "HIDDEN" : "APPROVED")}
                >
                  {r.status === "APPROVED" ? "Hide" : "Approve"}
                </Button>
                <Button size="sm" variant="danger" onClick={() => handleDelete(r.id)}>
                  <Trash2 className="h-3.5 w-3.5" />
                </Button>
              </div>
            </div>
          </div>
        ))}
      </div>

      {data && <Pagination page={data.page} totalPages={data.totalPages} onPageChange={setPage} />}
    </div>
  );
}
