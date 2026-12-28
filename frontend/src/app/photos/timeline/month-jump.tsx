"use client";

import { useEffect, useState } from "react";
import type { PhotoMonth } from "@backend/types/photos";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatMonth } from "../shared/format";
import { onPhotosChanged } from "../shared/photos-bus";

export function useMonths() {
  const [months, setMonths] = useState<PhotoMonth[]>([]);
  useEffect(() => {
    // Without the month list only the jump control is missing.
    const load = () => void photosApi.months().then(setMonths, () => setMonths([]));
    load();
    return onPhotosChanged(load);
  }, []);
  return months;
}

export function MonthJump({
  months,
  month,
  onPick,
}: {
  months: PhotoMonth[];
  month: string | null;
  onPick: (month: string | null) => void;
}) {
  if (months.length === 0) return null;
  return (
    <select
      aria-label={t("photos.jumpToMonth")}
      value={month ?? ""}
      onChange={(event) => onPick(event.target.value || null)}
      className="min-h-11 rounded-xl bg-card px-3 text-base text-white md:text-sm"
    >
      <option value="">{t("photos.allMonths")}</option>
      {months.map((entry) => (
        <option key={entry.month} value={entry.month}>
          {`${formatMonth(entry.month)} (${entry.count})`}
        </option>
      ))}
    </select>
  );
}

export function YearMonths({
  months,
  month,
  onPick,
}: {
  months: PhotoMonth[];
  month: string;
  onPick: (month: string) => void;
}) {
  const sameYear = months.filter((entry) => entry.month.startsWith(month.slice(0, 4)));
  return (
    <div role="group" aria-label={t("photos.jumpToMonth")} className="mb-5 flex gap-1 overflow-x-auto">
      {sameYear.map((entry) => (
        <button
          key={entry.month}
          type="button"
          aria-pressed={entry.month === month}
          onClick={() => onPick(entry.month)}
          className={cn(
            "min-h-11 shrink-0 cursor-pointer rounded-lg px-3 text-sm font-medium capitalize",
            entry.month === month ? "bg-secondary text-white" : "text-zinc-400 hover:bg-white/10",
          )}
        >
          {formatMonth(entry.month).split(" ")[0]}
        </button>
      ))}
    </div>
  );
}
