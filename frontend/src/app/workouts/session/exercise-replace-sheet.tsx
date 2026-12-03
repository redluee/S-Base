"use client";

import { useId } from "react";
import { Plus, X } from "lucide-react";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { ExerciseAutocomplete } from "@/app/workouts/(main)/exercises/exercise-autocomplete";
import { t } from "@/lib/lang";
import type { HistorySetInput } from "@/app/workouts/session/workout-session-helpers";

interface ExerciseReplaceSheetProps {
  open: boolean;
  currentName: string;
  query: string;
  onQueryChange: (value: string) => void;
  onClose: () => void;
  onReplace: (
    name: string,
    category?: string,
    equipment?: string,
    defaultRestTime?: number,
    defaultWeight?: number,
    defaultDistance?: number,
    defaultDuration?: number,
    perSide?: boolean,
    isAssisted?: boolean,
    lastSets?: HistorySetInput[],
  ) => void;
}

export function ExerciseReplaceSheet({ open, currentName, query, onQueryChange, onClose, onReplace }: ExerciseReplaceSheetProps) {
  const titleId = useId();
  const trimmed = query.trim();

  return (
    <ModalOverlay
      open={open}
      onClose={onClose}
      label={t("Replace Exercise")}
      labelledBy={titleId}
      className="items-end p-0 sm:items-center sm:p-4"
      popupClassName="w-full sm:max-w-lg motion-safe:transition-[translate,opacity] motion-safe:duration-[280ms] motion-safe:ease-[cubic-bezier(0.32,0.72,0,1)] data-[ending-style]:duration-150 data-[starting-style]:translate-y-full data-[ending-style]:translate-y-full sm:data-[starting-style]:translate-y-2 sm:data-[ending-style]:translate-y-2 sm:data-[starting-style]:opacity-0 sm:data-[ending-style]:opacity-0"
    >
      <div className="flex h-[85dvh] w-full flex-col rounded-t-[1.75rem] bg-card ring-1 ring-white/10 pb-[max(0.75rem,env(safe-area-inset-bottom))] sm:h-auto sm:max-h-[min(36rem,80dvh)] sm:rounded-[1.75rem] sm:pb-3">
        <div className="flex items-start gap-2 px-4 pt-4 sm:px-5">
          <div className="min-w-0 flex-1 pt-1.5">
            <h2 id={titleId} className="text-base font-medium text-foreground">
              {t("Replace Exercise")}
            </h2>
            <p className="text-xs text-muted-foreground break-words">{t("workout.replacing", { name: currentName })}</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label={t("Cancel")}
            title={t("Cancel")}
            className="-mr-1.5 inline-flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-white/[0.06] hover:text-foreground outline-none focus-visible:ring-3 focus-visible:ring-ring/50 cursor-pointer"
          >
            <X className="size-5" />
          </button>
        </div>

        <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain px-2 pt-3 sm:px-3">
          <div className="px-2">
            <ExerciseAutocomplete
              variant="inline"
              autoFocus
              value={query}
              onChange={onQueryChange}
              onSelect={(name, _sets, _reps, category, equipment, defaultRestTime, defaultWeight, defaultDistance, defaultDuration, perSide, isAssisted, lastSets) =>
                onReplace(name, category, equipment, defaultRestTime, defaultWeight, defaultDistance, defaultDuration, perSide, isAssisted, lastSets)
              }
              placeholder={t("Search exercise") + "..."}
              className="h-12 rounded-2xl text-base sm:text-sm"
            />
          </div>
          {!trimmed && <p className="px-4 pt-4 text-sm text-muted-foreground">{t("workout.replaceHint")}</p>}
          {trimmed && (
            <button
              type="button"
              onClick={() => onReplace(trimmed)}
              className="mt-1 flex w-full min-h-12 items-center gap-2 rounded-2xl px-4 text-left text-sm font-medium text-brand transition-colors hover:bg-white/[0.05] outline-none focus-visible:ring-3 focus-visible:ring-ring/50 cursor-pointer"
            >
              <Plus className="size-4 shrink-0" />
              <span className="min-w-0 break-words">{t("workout.setUpNamed", { name: trimmed })}</span>
            </button>
          )}
        </div>
      </div>
    </ModalOverlay>
  );
}
