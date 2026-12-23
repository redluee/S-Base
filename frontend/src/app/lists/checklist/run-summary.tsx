"use client";

import { forwardRef } from "react";
import type { Progress } from "@backend/shared/lists";
import type { ListRun } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { pillButton, surface } from "../shared/list-theme";
import { ProgressRing } from "./progress-ring";

interface Props {
  progress: Progress;
  run: ListRun | undefined;
  color: string;
  onOpenRun: () => void;
}

export const RunSummary = forwardRef<HTMLDivElement, Props>(function RunSummary({ progress, run, color, onOpenRun }, ref) {
  const { done, total } = progress;
  const complete = total > 0 && done === total;
  const heading = complete ? t("lists.checklist.allDone") : (run?.title?.trim() || t("lists.checklist.today"));
  const sub =
    total === 0
      ? t("lists.checklist.nothingToday")
      : complete
        ? run?.title?.trim() || t("lists.checklist.allDone.hint")
        : t("lists.checklist.remaining", { count: String(total - done) });
  return (
    <div ref={ref} className={`flex items-center gap-4 p-4 ${surface}`}>
      <ProgressRing done={done} total={total} color={color} />
      <div className="flex min-w-0 flex-1 flex-col gap-2.5">
        <div className="min-w-0">
          <p className="truncate text-base font-medium text-foreground" aria-live="polite">{heading}</p>
          <p className="truncate text-sm text-muted-foreground">{sub}</p>
        </div>
        <div className="flex gap-2">
          {run ? (
            <button
              type="button"
              onClick={onOpenRun}
              className={complete ? `${pillButton} self-start font-medium text-zinc-950 ring-0 hover:brightness-110` : `${pillButton} self-start`}
              style={complete ? { backgroundColor: color } : undefined}
            >
              {t("lists.checklist.finish")}
            </button>
          ) : (
            <button type="button" onClick={onOpenRun} className={`${pillButton} self-start`}>
              {t("lists.checklist.run.new")}
            </button>
          )}
        </div>
      </div>
    </div>
  );
});
