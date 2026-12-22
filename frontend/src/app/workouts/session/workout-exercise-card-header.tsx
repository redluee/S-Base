"use client";

import type { ReactNode } from "react";
import { Check, ChevronUp, ChevronDown, ChevronsDownUp, ChevronsUpDown, MoreVertical, Edit2, History, Trash2, RefreshCw } from "lucide-react";
import { Menu } from "@base-ui/react/menu";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { ExerciseVolumeCounter } from "@/app/workouts/session/exercise-volume-counter";
import { exerciseVolume } from "@/app/workouts/session/workout-session-helpers";
import type { WorkoutExerciseCardProps } from "@/app/workouts/session/workout-exercise-card";

const actionButton =
  "min-h-11 min-w-11 inline-flex items-center justify-center rounded-full text-muted-foreground hover:text-brand hover:bg-white/[0.06] disabled:opacity-20 disabled:hover:text-muted-foreground disabled:hover:bg-transparent transition-colors cursor-pointer outline-none focus-visible:ring-3 focus-visible:ring-ring/50";
const menuItem =
  "flex w-full min-h-11 items-center px-4 text-sm text-zinc-300 data-[highlighted]:bg-zinc-800 outline-none text-left cursor-pointer";

type HeaderProps = Pick<
  WorkoutExerciseCardProps,
  | "ex"
  | "exIdx"
  | "totalExercises"
  | "setReplacingExerciseId"
  | "setReplaceName"
  | "moveExerciseUpDirect"
  | "moveExerciseDownDirect"
  | "activeMenuExerciseId"
  | "setActiveMenuExerciseId"
  | "setHistoryExerciseName"
  | "onStartEditing"
> & {
  allSetsDone: boolean;
  expanded: boolean;
  summary: string | null;
  onToggleExpanded: () => void;
  onRequestRemove: () => void;
  tagChip?: ReactNode;
};

export function ExerciseCardHeader({
  ex,
  exIdx,
  totalExercises,
  setReplacingExerciseId,
  setReplaceName,
  moveExerciseUpDirect,
  moveExerciseDownDirect,
  activeMenuExerciseId,
  setActiveMenuExerciseId,
  setHistoryExerciseName,
  onStartEditing,
  allSetsDone,
  expanded,
  summary,
  onToggleExpanded,
  onRequestRemove,
  tagChip,
}: HeaderProps) {
  const menuOpen = activeMenuExerciseId === ex.sessionExerciseId;

  return (
    <div className="@container">
      <div className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-2">
        <h3 className="col-span-2 min-w-0 font-medium text-foreground text-base sm:text-lg break-words @md:col-span-1">
          <button
            type="button"
            onClick={onToggleExpanded}
            aria-expanded={expanded}
            className="flex w-full items-center gap-3 min-h-11 text-left cursor-pointer outline-none focus-visible:ring-3 focus-visible:ring-ring/50 rounded-full"
          >
            <span
              aria-hidden="true"
              className={cn(
                "size-9 shrink-0 inline-flex items-center justify-center rounded-full text-sm tabular-nums transition-colors",
                allSetsDone ? "bg-brand text-zinc-950" : "bg-white/[0.06] text-brand"
              )}
            >
              {exIdx + 1}
            </span>
            <span className="min-w-0 flex flex-col">
              <span>{ex.exerciseName}</span>
              {summary && <span className="text-xs font-normal text-muted-foreground tabular-nums">{summary}</span>}
            </span>
            {allSetsDone && (
              <span
                role="img"
                aria-label={t("All sets completed")}
                className="inline-flex items-center justify-center size-5 rounded-full bg-brand/20 text-brand animate-scale-in shrink-0"
              >
                <Check className="size-3 stroke-[3px]" />
              </span>
            )}
            <ExerciseVolumeCounter volume={exerciseVolume(ex)} />
          </button>
        </h3>

        <div className="col-span-2 flex flex-wrap items-center justify-between gap-x-2 @md:contents">
          {tagChip && <div className="min-w-0 max-w-full @md:col-span-2 @md:row-start-2">{tagChip}</div>}

          <div className="ml-auto -mr-1.5 flex items-center @md:col-start-2 @md:row-start-1 @md:mr-0">
            <button
              type="button"
              onClick={onToggleExpanded}
              aria-expanded={expanded}
              className={actionButton}
              title={expanded ? t("Collapse exercise") : t("Expand exercise")}
              aria-label={expanded ? t("Collapse exercise") : t("Expand exercise")}
            >
              {expanded ? <ChevronsDownUp className="size-5" /> : <ChevronsUpDown className="size-5" />}
            </button>
            {totalExercises > 1 && (
              <>
                <button
                  type="button"
                  disabled={exIdx === 0}
                  onClick={() => moveExerciseUpDirect(exIdx)}
                  className={actionButton}
                  title={t("Move Up")}
                  aria-label={t("Move Up")}
                >
                  <ChevronUp className="size-5" />
                </button>
                <button
                  type="button"
                  disabled={exIdx === totalExercises - 1}
                  onClick={() => moveExerciseDownDirect(exIdx)}
                  className={actionButton}
                  title={t("Move Down")}
                  aria-label={t("Move Down")}
                >
                  <ChevronDown className="size-5" />
                </button>
              </>
            )}

            <Menu.Root
              open={menuOpen}
              onOpenChange={(open) => setActiveMenuExerciseId(open ? (ex.sessionExerciseId ?? null) : null)}
            >
              <Menu.Trigger
                aria-label={t("More options")}
                className={cn(actionButton, "hover:text-foreground data-[popup-open]:bg-white/10")}
              >
                <MoreVertical className="size-5" />
              </Menu.Trigger>
              <Menu.Portal>
                <Menu.Positioner align="end" sideOffset={4} className="z-50">
                  <Menu.Popup className="w-52 max-w-[calc(100vw-2rem)] rounded-2xl bg-zinc-900 ring-1 ring-white/10 py-1.5 text-sm outline-none">
                    {onStartEditing && (
                      <Menu.Item className={menuItem} onClick={() => onStartEditing(exIdx)}>
                        <Edit2 className="size-4 mr-2 text-zinc-500" />
                        {t("Edit Exercise")}
                      </Menu.Item>
                    )}
                    <Menu.Item
                      className={menuItem}
                      onClick={() => {
                        setReplacingExerciseId(ex.sessionExerciseId!);
                        setReplaceName("");
                      }}
                    >
                      <RefreshCw className="size-4 mr-2 text-zinc-500" />
                      {t("Replace Exercise")}
                    </Menu.Item>
                    <Menu.Item className={menuItem} onClick={() => setHistoryExerciseName(ex.exerciseName, ex.equipment)}>
                      <History className="size-4 mr-2 text-zinc-500" />
                      {t("View History")}
                    </Menu.Item>
                    <hr className="border-zinc-800 my-1" />
                    <Menu.Item
                      className={cn(menuItem, "text-destructive")}
                      onClick={() => onRequestRemove()}
                    >
                      <Trash2 className="size-4 mr-2" />
                      {t("Remove")}
                    </Menu.Item>
                  </Menu.Popup>
                </Menu.Positioner>
              </Menu.Portal>
            </Menu.Root>
          </div>
        </div>
      </div>
    </div>
  );
}
