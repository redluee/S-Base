"use client";

import { t } from "@/lib/lang";
import { Sheet } from "./sheet";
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
    <Sheet title={t("notes.deliverablePicker.title")} onClose={onClose} className="md:max-w-md">
        <DeliverablePicker
          projectId={projectId}
          value={value}
          onChange={(id) => {
            onChange(id);
            onClose();
          }}
          className="min-h-11 w-full rounded-lg border border-border bg-card px-3 text-sm text-foreground"
        />
    </Sheet>
  );
}
