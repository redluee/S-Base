"use client";

import { t } from "@/lib/lang";
import { DeliverablePicker } from "./deliverable-picker";

export function DeliverableSheet({
  projectId,
  value,
  onChange,
  onClose,
}: {
  projectId: string;
  value: string | null | undefined;
  onChange: (id: string | null) => void;
  onClose: () => void;
}) {
  return (
    <div className="fixed inset-0 z-50 flex items-end bg-black/70 md:items-center md:justify-center" role="dialog" aria-modal="true" aria-label={t("notes.deliverablePicker.title")}>
      <div className="w-full rounded-t-2xl border border-border bg-background p-4 pb-[calc(16px+env(safe-area-inset-bottom))] md:max-w-md md:rounded-2xl">
        <div className="mb-3 flex items-center justify-between">
          <h2 className="font-medium">{t("notes.deliverablePicker.title")}</h2>
          <button type="button" onClick={onClose} className="min-h-11 px-3 text-sm text-muted-foreground">
            {t("notes.close")}
          </button>
        </div>
        <DeliverablePicker
          projectId={projectId}
          value={value}
          onChange={(id) => {
            onChange(id);
            onClose();
          }}
          className="min-h-11 w-full rounded-lg border border-border bg-card px-3 text-sm text-foreground"
        />
      </div>
    </div>
  );
}
