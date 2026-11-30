"use client";

import { t } from "@/lib/lang";
import { ExerciseEditBlock, type ExerciseRowData } from "@/app/workouts/(main)/exercises/exercise-edit-block";
import { WorkoutExerciseCard, type WorkoutExerciseCardProps } from "@/app/workouts/session/workout-exercise-card";
import { AddExerciseControls, type AddExerciseControlsProps } from "@/app/workouts/session/workout-session-add-exercise";
import { activeExerciseIndex, areAllExercisesFinished } from "@/app/workouts/session/workout-exercise-card-utils";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";
import { Dumbbell, Trophy } from "lucide-react";
import type { SessionExercise } from "@backend/types/shared";

interface WorkoutSessionExerciseListProps {
  exercises: SessionExercise[];
  cardProps: Omit<WorkoutExerciseCardProps, "ex" | "exIdx" | "totalExercises" | "active">;
  addControls: AddExerciseControlsProps;
  unknownExerciseDraft: ExerciseRowData | null;
  setUnknownExerciseDraft: (updater: ((prev: ExerciseRowData | null) => ExerciseRowData | null) | ExerciseRowData | null) => void;
  addExerciseFromDraft: (draft: ExerciseRowData) => void;
  editingExerciseIdx: number | null;
  editingExerciseDraft: ExerciseRowData | null;
  setEditingExerciseIdx: (idx: number | null) => void;
  setEditingExerciseDraft: (updater: ((prev: ExerciseRowData | null) => ExerciseRowData | null) | ExerciseRowData | null) => void;
  saveEditedExercise: (exIdx: number, draft: ExerciseRowData) => void;
  onFinish?: () => void;
}

function FinishButton({ onFinish, allFinished }: { onFinish: () => void; allFinished: boolean }) {
  return (
    <Button
      variant={allFinished ? "default" : "outline"}
      onClick={onFinish}
      className={cn(
        "w-full sm:w-64 min-h-12 rounded-full font-semibold",
        allFinished && "bg-brand hover:bg-brand-hover text-zinc-900 shadow-[0_0_2rem_color-mix(in_oklab,var(--color-brand)_35%,transparent)]"
      )}
    >
      <Trophy className="size-4 mr-1.5" />
      {t("Finish")}
    </Button>
  );
}

export function WorkoutSessionExerciseList({
  exercises,
  cardProps,
  addControls,
  unknownExerciseDraft,
  setUnknownExerciseDraft,
  addExerciseFromDraft,
  editingExerciseIdx,
  editingExerciseDraft,
  setEditingExerciseIdx,
  setEditingExerciseDraft,
  saveEditedExercise,
  onFinish,
}: WorkoutSessionExerciseListProps) {
  const allFinished = areAllExercisesFinished(exercises);
  const activeIdx = activeExerciseIndex(exercises);

  if (exercises.length === 0) {
    return (
      <div className="flex-1 flex flex-col gap-6 pb-20 max-[375px]:-mx-4">
        {unknownExerciseDraft ? (
          <div className="flex-1 flex flex-col gap-6 px-1 sm:px-0">
            <div className="flex items-center justify-between px-1 mb-2">
              <h2 className="text-sm font-medium text-muted-foreground">{t("Add New Exercise")}</h2>
            </div>
            <ExerciseEditBlock
              exercise={unknownExerciseDraft}
              index={0}
              onChange={(fields) => setUnknownExerciseDraft((prev) => prev ? { ...prev, ...fields } : null)}
              onSave={() => addExerciseFromDraft(unknownExerciseDraft)}
              onCancel={() => setUnknownExerciseDraft(null)}
              saveButtonLabel={t("Add to workout")}
            />
          </div>
        ) : (
          <div className="flex-1 flex flex-col items-center justify-center py-20 text-center">
            <Dumbbell className="size-12 text-zinc-600 mb-3" />
            <p className="text-sm text-muted-foreground mb-4">
              {t("No exercises yet. Add one to start.")}
            </p>
            <AddExerciseControls
              {...addControls}
              buttonClassName="bg-brand hover:bg-brand-hover text-zinc-900 font-semibold w-full sm:w-64 min-h-11"
            />
            {onFinish && (
              <div className="mt-3 flex w-full justify-center">
                <FinishButton onFinish={onFinish} allFinished={false} />
              </div>
            )}
          </div>
        )}
      </div>
    );
  }

  return (
    <div className="flex-1 flex flex-col gap-4 pb-20 max-[375px]:-mx-4">
      <div className="flex items-center justify-between px-3 sm:px-4">
        <h2 className="text-sm font-medium text-muted-foreground">{t("Exercises")}</h2>
        <span className="text-xs font-medium px-3 py-1 rounded-full bg-white/[0.06] text-brand">
          {exercises.length} {exercises.length === 1 ? t("exercise") : t("exercises")}
        </span>
      </div>
      {exercises.map((ex: SessionExercise, exIdx: number) => {
        if (editingExerciseIdx === exIdx && editingExerciseDraft) {
          return (
            <div key={ex.sessionExerciseId ?? exIdx} className="mb-4">
              <ExerciseEditBlock
                exercise={editingExerciseDraft}
                index={exIdx}
                onChange={(fields) =>
                  setEditingExerciseDraft((prev) => (prev ? { ...prev, ...fields } : null))
                }
                onSave={() => saveEditedExercise(exIdx, editingExerciseDraft)}
                onCancel={() => {
                  setEditingExerciseIdx(null);
                  setEditingExerciseDraft(null);
                }}
                saveButtonLabel={t("Save Changes")}
              />
            </div>
          );
        }

        return (
          <WorkoutExerciseCard
        key={ex.sessionExerciseId ?? exIdx}
        ex={ex}
        exIdx={exIdx}
        totalExercises={exercises.length}
        active={exIdx === activeIdx}
        {...cardProps}
      />
        );
      })}


      {unknownExerciseDraft ? (
        <div className="mt-4 flex flex-col gap-3">
          <div className="flex items-center justify-between px-1">
            <h3 className="text-sm font-medium text-muted-foreground">{t("Add New Exercise")}</h3>
          </div>
          <ExerciseEditBlock
            exercise={unknownExerciseDraft}
            index={exercises.length}
            onChange={(fields) => setUnknownExerciseDraft((prev) => prev ? { ...prev, ...fields } : null)}
            onSave={() => addExerciseFromDraft(unknownExerciseDraft)}
            onCancel={() => setUnknownExerciseDraft(null)}
            saveButtonLabel={t("Add to workout")}
          />
        </div>
      ) : (
        <div className="mt-4 flex flex-col items-center justify-center gap-3">
          <AddExerciseControls
            {...addControls}
            buttonClassName="rounded-full bg-white/[0.06] hover:bg-white/10 text-brand font-semibold w-full sm:w-64 min-h-12"
          />
          {onFinish && <FinishButton onFinish={onFinish} allFinished={allFinished} />}
        </div>
      )}
    </div>
  );
}
