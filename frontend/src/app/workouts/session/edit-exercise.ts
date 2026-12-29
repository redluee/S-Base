import type { SessionExercise, SessionSet } from "@backend/types/shared";
import { DEFAULT_REPS, DEFAULT_REST_SECONDS } from "@backend/shared/workout";
import type { ExerciseRowData } from "@/app/workouts/(main)/exercises/exercise-edit-block";
import { parseClock } from "@/app/workouts/duration";
import { setExerciseAssisted } from "@/app/workouts/session/offline-workout";
import { buildEditDraft, parseDraftValues } from "@/app/workouts/session/workout-session-helpers";

const EDITED_FIELDS = "reps,weight,distance,duration";

type SetTargets = Pick<SessionSet, "reps" | "weight" | "distance" | "duration">;

function draftTargets(draft: ExerciseRowData): SetTargets {
  const { numReps, weightVal, distVal, durationSecs } = parseDraftValues(draft);
  return {
    reps: draft.trackingFields.reps ? (numReps ?? DEFAULT_REPS) : null,
    weight: draft.trackingFields.weight ? weightVal : null,
    distance: draft.trackingFields.distance ? distVal : null,
    duration: draft.trackingFields.time ? durationSecs : null,
  };
}

function newSet(setNumber: number, targets: SetTargets): SessionSet {
  return { setNumber, editedFields: EDITED_FIELDS, ...targets, rpe: null, heartRate: null, completed: 0 };
}

export function setsFromDraft(draft: ExerciseRowData): SessionSet[] {
  const targets = draftTargets(draft);
  return Array.from({ length: parseDraftValues(draft).numSets }, (_, i) => newSet(i + 1, targets));
}

// The form shows one value per field, taken from the first set. Only a value the user changed
// goes to the other sets, and never to a set that is already done.
function editedSets(exercise: SessionExercise, draft: ExerciseRowData): SessionSet[] {
  const existing = exercise.sets ?? [];
  const wanted = draftTargets(draft);
  const shown = draftTargets(buildEditDraft(exercise));
  const tracked = { reps: "reps", weight: "weight", distance: "distance", duration: "time" } as const;

  const valueFor = (field: keyof SetTargets, current: SessionSet | undefined, done: boolean) => {
    if (!draft.trackingFields[tracked[field]]) return null;
    const changed = Math.abs(wanted[field] ?? 0) !== Math.abs(shown[field] ?? 0);
    if (changed && !done) return wanted[field];
    return current?.[field] ?? wanted[field];
  };

  const { numSets } = parseDraftValues(draft);
  const last = existing[existing.length - 1];
  return Array.from({ length: numSets }, (_, i) => {
    const current = existing[i];
    const source = current ?? last;
    const done = current?.completed === 1;
    const targets: SetTargets = {
      reps: valueFor("reps", source, done),
      weight: valueFor("weight", source, done),
      distance: valueFor("distance", source, done),
      duration: valueFor("duration", source, done),
    };
    return current ? { ...current, ...targets, setNumber: i + 1, editedFields: EDITED_FIELDS } : newSet(i + 1, targets);
  });
}

export function applyExerciseDraft(
  exercise: SessionExercise,
  draft: ExerciseRowData,
  mode: "edit" | "replace"
): SessionExercise {
  const { cat, eq } = parseDraftValues(draft);
  const targets = draftTargets(draft);
  const restTime = parseClock(draft.defaultRestTime) ?? DEFAULT_REST_SECONDS;
  const isAssisted = draft.isAssisted ? 1 : 0;
  const perSide = draft.perSide ? 1 : 0;

  return setExerciseAssisted(
    {
      ...exercise,
      exerciseName: draft.name.trim(),
      category: cat,
      equipment: eq,
      perSide,
      restTime,
      sets: mode === "edit" ? editedSets(exercise, draft) : setsFromDraft(draft),
      templateExercise: {
        ...(exercise.templateExercise ?? {}),
        defaultReps: targets.reps,
        defaultDuration: targets.duration,
        defaultWeight: targets.weight,
        defaultDistance: targets.distance,
        defaultRestTime: restTime,
        perSide,
        isAssisted,
      },
    },
    draft.isAssisted
  );
}
