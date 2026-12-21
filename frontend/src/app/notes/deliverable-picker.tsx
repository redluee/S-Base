"use client";

import { useMemo } from "react";
import { t } from "@/lib/lang";
import { projectDeliverables } from "./deliverable-helpers";
import { useStore } from "./store-context";

export function DeliverablePicker({
  projectId,
  value,
  onChange,
  className,
}: {
  projectId: string | null;
  value: string | null | undefined;
  onChange: (id: string | null) => void;
  className?: string;
}) {
  const store = useStore();
  const options = useMemo(() => (projectId ? projectDeliverables(store.items.values(), projectId) : []), [store.items, projectId]);
  if (!projectId) return null;
  return (
    <label className="flex flex-col gap-1 text-xs text-muted-foreground md:col-span-2">
      {t("notes.deliverablePicker.label")}
      <select value={value ?? ""} onChange={(e) => onChange(e.target.value || null)} className={className}>
        <option value="">{t("notes.deliverablePicker.none")}</option>
        {options.map((d) => (
          <option key={d.id} value={d.id}>
            {d.data.name || t("notes.deliverables.untitled")}
          </option>
        ))}
      </select>
    </label>
  );
}
