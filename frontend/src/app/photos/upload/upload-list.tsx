"use client";

import { X } from "lucide-react";
import { useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { IconButton } from "../shared/icon-button";
import type { UploadItem } from "./upload-types";

const PAGE = 60;

function statusText(item: UploadItem): string {
  if (item.state === "uploading") return `${Math.floor((item.sent / item.size) * 100)}%`;
  if (item.state === "error") return item.error ? t(item.error) : t("photos.uploadFailed");
  return t(`photos.uploadState.${item.state}`);
}

const ORDER: Record<UploadItem["state"], number> = {
  error: 0,
  unsupported: 1,
  uploading: 2,
  hashing: 3,
  waiting: 4,
  queued: 5,
  done: 6,
  duplicate: 7,
  deleted: 8,
};

export function UploadList({ items, onCancel }: { items: UploadItem[]; onCancel: (key: string) => void }) {
  const [limit, setLimit] = useState(PAGE);
  const sorted = [...items].sort((a, b) => ORDER[a.state] - ORDER[b.state]);

  return (
    <ul>
      {sorted.slice(0, limit).map((item) => {
        const busy = ["queued", "hashing", "uploading", "waiting", "error"].includes(item.state);
        const full = ["done", "duplicate", "deleted"].includes(item.state);
        return (
          <li key={item.key} className="flex items-center gap-1 border-t border-white/10 py-2">
            <div className="min-w-0 flex-1">
              <div className={cn("mb-1.5 flex justify-between gap-x-3 text-sm", item.state === "error" && "flex-col")}>
                <span className="min-w-0 break-all text-white">{item.name}</span>
                <span className={cn(item.state === "error" ? "text-destructive" : "shrink-0 text-right text-zinc-400")}>
                  {statusText(item)}
                </span>
              </div>
              <div className="h-1 overflow-hidden rounded-full bg-white/10">
                <div
                  className={cn("h-full rounded-full", item.state === "done" || busy ? "bg-brand" : "bg-zinc-500")}
                  style={{ width: `${full ? 100 : item.size ? (item.sent / item.size) * 100 : 0}%` }}
                />
              </div>
            </div>
            {busy && (
              <IconButton label={t("photos.cancelFile", { name: item.name })} onClick={() => onCancel(item.key)}>
                <X className="size-4" />
              </IconButton>
            )}
          </li>
        );
      })}
      {sorted.length > limit && (
        <li className="border-t border-white/10">
          <button type="button" onClick={() => setLimit(limit + PAGE)} className="min-h-11 w-full cursor-pointer text-sm text-zinc-300">
            {t("photos.showMore", { count: String(sorted.length - limit) })}
          </button>
        </li>
      )}
    </ul>
  );
}
