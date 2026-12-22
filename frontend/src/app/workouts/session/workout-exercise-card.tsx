"use client";

import { useEffect, useId, useRef, useState } from "react";
import { Plus } from "lucide-react";
import { Button } from "@/components/ui/button";
import { WeightTypeChip, WeightTypePanel } from "@/app/workouts/session/workout-exercise-tags";
import { ExerciseReplaceSheet } from "@/app/workouts/session/exercise-replace-sheet";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { ExerciseCardHeader } from "@/app/workouts/session/workout-exercise-card-header";
import { SetsTable } from "@/app/workouts/session/workout-sets-table";
import type { SessionExercise, SessionSet } from "@backend/types/shared";
import { DEFAULT_CATEGORY } from "@backend/shared/workout";
import { isExerciseFinished, resolveExpanded } from "@/app/workouts/session/workout-exercise-card-utils";
import { scrollToSessionExercise } from "@/app/workouts/session/workout-session-helpers";

export { isTimedExercise, isSetZero, describeTarget } from "@/app/workouts/session/workout-exercise-card-utils";

export interface WorkoutExerciseCardProps {
  ex: SessionExercise;
  exIdx: number;
  totalExercises: number;
  active: boolean;
  saving: boolean;
  replacingExerciseId: number | null;
  setReplacingExerciseId: (id: number | null) => void;
  replaceName: string;
  setReplaceName: (name: string) => void;
  replaceExercise: (
    id: number,
    name: string,
    category?: string,
    equipment?: string,
    defaultRestTime?: number,
    defaultWeight?: number,
    defaultDistance?: number,
    defaultDuration?: number,
    perSide?: boolean,
    isAssisted?: boolean,
    lastSets?: Array<{
      setNumber: number;
      reps?: number | null;
      weight?: number | null;
      distance?: number | null;
      duration?: number | null;
      rpe?: number | null;
      heartRate?: number | null;
    }>
  ) => void;
  updateCategory: (idx: number, category: string) => Promise<void>;
  updateEquipment: (idx: number, equipment: string) => Promise<void>;
  updateIsAssisted: (idx: number, isAssisted: boolean) => Promise<void>;
  removeExercise: (id: number) => void;
  moveExerciseUpDirect: (idx: number) => void;
  moveExerciseDownDirect: (idx: number) => void;
  updateSet: (exIdx: number, setIdx: number, field: keyof SessionSet, value: number | string | null | undefined) => void;
  addSet: (exIdx: number) => void;
  toggleSetCompleted: (exIdx: number, setIdx: number) => void;
  removeSet: (exIdx: number, setIdx: number) => void;
  previousSetsMap: Record<string, SessionSet[]>;
  activeRestExerciseIdx: number | null;
  activeRestSetIdx: number | null;
  restSecondsLeft: number;
  restTotalSeconds: number;
  restActive: boolean;
  lastCompletedSet: { exIdx: number; setIdx: number } | null;
  activeMenuExerciseId: number | null;
  setActiveMenuExerciseId: (id: number | null) => void;
  activeEquipmentMenuExerciseId: number | null;
  setActiveEquipmentMenuExerciseId: (id: number | null) => void;
  setHistoryExerciseName: (name: string | null, equipment?: string | null) => void;
  startRestTimer: (exIdx: number, setIdx: number, customTime?: number) => void;
  stopRestTimer: () => void;
  adjustRestTimer: (seconds: number) => void;
  onStartRepTimer?: (exIdx: number, setIdx: number, targetDurationSeconds?: number | null) => void;
  onStartEditing?: (exIdx: number) => void;
  highlightZeroReps?: boolean;
  soundEnabled?: boolean;
  toggleSound?: () => void;
}

export function WorkoutExerciseCard({
  ex,
  exIdx,
  totalExercises,
  active,
  replacingExerciseId,
  setReplacingExerciseId,
  replaceName,
  setReplaceName,
  replaceExercise,
  updateCategory,
  updateEquipment,
  updateIsAssisted,
  removeExercise,
  moveExerciseUpDirect,
  moveExerciseDownDirect,
  updateSet,
  addSet,
  toggleSetCompleted,
  removeSet,
  previousSetsMap,
  activeRestExerciseIdx,
  activeRestSetIdx,
  restSecondsLeft,
  restTotalSeconds,
  restActive,
  lastCompletedSet,
  activeMenuExerciseId,
  setActiveMenuExerciseId,
  setHistoryExerciseName,
  stopRestTimer,
  adjustRestTimer,
  onStartRepTimer,
  onStartEditing,
  highlightZeroReps,
  soundEnabled,
  toggleSound,
}: WorkoutExerciseCardProps) {
  const allSetsDone = isExerciseFinished(ex);
  const [confirmRemove, setConfirmRemove] = useState(false);
  const [override, setOverride] = useState<{ forActive: boolean; open: boolean } | null>(null);
  const expanded = resolveExpanded(active, override);
  const replacing = replacingExerciseId != null && replacingExerciseId === ex.sessionExerciseId;
  const [tagsOpen, setTagsOpen] = useState(false);
  const tagsPanelId = useId();
  const tagChipRef = useRef<HTMLButtonElement>(null);
  const tagPanelRef = useRef<HTMLDivElement>(null);
  const showTags = expanded && tagsOpen;

  useEffect(() => {
    if (!showTags) return;
    const handlePointerDown = (event: PointerEvent) => {
      const target = event.target as Node;
      if (tagChipRef.current?.contains(target) || tagPanelRef.current?.contains(target)) return;
      setTagsOpen(false);
    };
    document.addEventListener("pointerdown", handlePointerDown);
    return () => document.removeEventListener("pointerdown", handlePointerDown);
  }, [showTags]);

  const closeReplace = () => {
    setReplacingExerciseId(null);
    setReplaceName("");
  };
  const wasActive = useRef(active);
  const doneSets = (ex.sets ?? []).filter((set) => set.completed === 1).length;

  const [settled, setSettled] = useState(expanded);

  useEffect(() => {
    const timer = setTimeout(() => setSettled(expanded), 320);
    return () => clearTimeout(timer);
  }, [expanded]);

  const toggleExpanded = () => setOverride({ forActive: active, open: !expanded });

  useEffect(() => {
    if (active && !wasActive.current && ex.sessionExerciseId != null) scrollToSessionExercise(ex.sessionExerciseId);
    wasActive.current = active;
  }, [active, ex.sessionExerciseId]);

  return (
    <div
      id={`session-exercise-${ex.sessionExerciseId ?? exIdx}`}
      data-ex-id={ex.sessionExerciseId ?? exIdx}
      onClick={(event) => {
        if (expanded) return;
        const target = event.target as Element;
        if (!event.currentTarget.contains(target) || target.closest("button, a, input, [role=menu]")) return;
        toggleExpanded();
      }}
      className={cn(
        !expanded && "cursor-pointer",
        "scroll-mt-32 rounded-[1.75rem] bg-card px-3 pt-3 pb-3 sm:px-5 sm:pt-4 sm:pb-5 relative transition-shadow duration-300 max-[375px]:rounded-none max-[375px]:bg-transparent max-[375px]:ring-0",
        allSetsDone ? "ring-1 ring-brand/40" : "ring-1 ring-white/[0.06]",
        exIdx > 0 && "max-[375px]:border-t max-[375px]:border-white/[0.06]"
      )}
    >
      <ExerciseCardHeader
        ex={ex}
        exIdx={exIdx}
        totalExercises={totalExercises}
        setReplacingExerciseId={setReplacingExerciseId}
        setReplaceName={setReplaceName}
        moveExerciseUpDirect={moveExerciseUpDirect}
        moveExerciseDownDirect={moveExerciseDownDirect}
        activeMenuExerciseId={activeMenuExerciseId}
        setActiveMenuExerciseId={setActiveMenuExerciseId}
        setHistoryExerciseName={setHistoryExerciseName}
        onStartEditing={onStartEditing}
        allSetsDone={allSetsDone}
        expanded={expanded}
        summary={!expanded && (ex.sets?.length ?? 0) > 0 ? `${doneSets}/${ex.sets.length} ${t("sets done")}` : null}
        onToggleExpanded={toggleExpanded}
        onRequestRemove={() => setConfirmRemove(true)}
        tagChip={
          expanded ? (
            <WeightTypeChip
              ref={tagChipRef}
              category={ex.category ?? DEFAULT_CATEGORY}
              equipment={ex.equipment ?? ""}
              isAssisted={Boolean(ex.isAssisted)}
              open={showTags}
              panelId={tagsPanelId}
              onToggle={() => setTagsOpen((open) => !open)}
            />
          ) : null
        }
      />

      <div
        inert={!expanded}
        aria-hidden={!expanded}
        className={cn(
          "grid transition-[grid-template-rows,opacity] duration-300 ease-out motion-reduce:transition-none",
          expanded ? "grid-rows-[1fr] opacity-100" : "grid-rows-[0fr] opacity-0"
        )}
      >
      <div className={cn("-mx-3 min-h-0 px-3 sm:-mx-5 sm:px-5", !expanded || !settled ? "overflow-hidden" : "overflow-visible")}>
      <WeightTypePanel
        ref={tagPanelRef}
        id={tagsPanelId}
        open={showTags}
        category={ex.category ?? DEFAULT_CATEGORY}
        equipment={ex.equipment ?? ""}
        isAssisted={Boolean(ex.isAssisted)}
        onChange={(cat, eq) => {
          if (cat !== ex.category) {
            updateCategory(exIdx, cat);
          }
          updateEquipment(exIdx, eq);
        }}
        onToggleAssisted={(val) => updateIsAssisted(exIdx, val)}
        onClose={() => {
          setTagsOpen(false);
          tagChipRef.current?.focus();
        }}
      />

      {ex.sets?.length > 0 && (
        <SetsTable
          ex={ex}
          exIdx={exIdx}
          previousSetsMap={previousSetsMap}
          updateSet={updateSet}
          toggleSetCompleted={toggleSetCompleted}
          removeSet={removeSet}
          activeRestExerciseIdx={activeRestExerciseIdx}
          activeRestSetIdx={activeRestSetIdx}
          restSecondsLeft={restSecondsLeft}
          restTotalSeconds={restTotalSeconds}
          restActive={restActive}
          lastCompletedSet={lastCompletedSet}
          stopRestTimer={stopRestTimer}
          adjustRestTimer={adjustRestTimer}
          onStartRepTimer={onStartRepTimer}
          highlightZeroReps={highlightZeroReps}
          soundEnabled={soundEnabled}
          toggleSound={toggleSound}
        />
      )}

      <div className="flex gap-2">
        <Button
          variant="ghost"
          onClick={() => addSet(exIdx)}
          className="flex-1 min-w-0 min-h-11 rounded-full bg-white/[0.04] text-muted-foreground hover:text-brand hover:bg-white/[0.08] text-sm transition-colors"
        >
          <Plus className="size-4 mr-1" />
          {t("Add Set")}
        </Button>
      </div>
      </div>
      </div>

      <ExerciseReplaceSheet
        open={replacing}
        currentName={ex.exerciseName}
        query={replacing ? replaceName : ""}
        onQueryChange={setReplaceName}
        onClose={closeReplace}
        onReplace={(name, category, equipment, defaultRestTime, defaultWeight, defaultDistance, defaultDuration, perSide, isAssisted, lastSets) =>
          replaceExercise(ex.sessionExerciseId!, name, category, equipment, defaultRestTime, defaultWeight, defaultDistance, defaultDuration, perSide, isAssisted, lastSets)
        }
      />

      <ConfirmDialog
        open={confirmRemove}
        title={t("Remove this exercise?")}
        description={t("The exercise and all its sets are removed from this workout.")}
        cancelLabel={t("Cancel")}
        confirmLabel={t("Remove")}
        tone="destructive"
        onCancel={() => setConfirmRemove(false)}
        onConfirm={() => {
          setConfirmRemove(false);
          removeExercise(ex.sessionExerciseId!);
        }}
      />
    </div>
  );
}
