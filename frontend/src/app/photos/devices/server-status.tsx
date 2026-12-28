"use client";

import type { PhotoStatus } from "@backend/types/photos";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { formatBytes, jobCount } from "./pairing";

export function ServerStatus({ status, onRetried }: { status: PhotoStatus; onRetried: () => void }) {
  const { error, report, clear } = useActionError();
  const failed = jobCount(status, ["failed"]);
  const rows = [
    ["assets", status.assets.toLocaleString("nl-NL")],
    ["bytes", formatBytes(status.bytes)],
    ["free", status.freeBytes === null ? t("photos.status.unknown") : formatBytes(status.freeBytes)],
    ["waiting", jobCount(status, ["queued", "running"]).toLocaleString("nl-NL")],
    ["failed", failed.toLocaleString("nl-NL")],
    ["worker", status.workerSeenAt ? new Date(status.workerSeenAt).toLocaleString("nl-NL", { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }) : t("photos.status.never")],
  ];

  const retry = async () => {
    clear();
    try {
      await photosApi.retryJobs();
      onRetried();
    } catch (err) {
      report(err, "photos.status.retryFailed");
    }
  };

  return (
    <section className="flex flex-col gap-2">
      <h2 className="text-base font-semibold">{t("photos.status.title")}</h2>
      <dl className="flex flex-col text-sm">
        {rows.map(([key, value]) => (
          <div key={key} className="flex items-baseline justify-between gap-4 border-t border-border py-2">
            <dt className="text-muted-foreground">{t(`photos.status.${key}`)}</dt>
            <dd className="text-right font-medium tabular-nums">{value}</dd>
          </div>
        ))}
      </dl>
      <InlineAlert>{error}</InlineAlert>
      {failed > 0 && (
        <Button variant="secondary" className="min-h-11 self-start px-4" onClick={retry}>
          {t("photos.status.retry")}
        </Button>
      )}
    </section>
  );
}
