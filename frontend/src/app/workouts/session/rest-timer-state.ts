import type { SessionExercise } from "@backend/types/shared";

export function restFillScale(active: boolean, secondsLeft: number, totalSeconds: number): number {
  if (!active || totalSeconds <= 0) return 1;
  return Math.min(1, Math.max(0, (secondsLeft - 1) / totalSeconds));
}

export function restExerciseAfterMove(restIdx: number | null, from: number, to: number): number | null {
  if (restIdx === from) return to;
  if (restIdx === to) return from;
  return restIdx;
}

export function restExerciseAfterRemoval(restIdx: number | null, removedIdx: number): number | null {
  if (restIdx === null || restIdx === removedIdx) return null;
  return restIdx > removedIdx ? restIdx - 1 : restIdx;
}

export function nextRestSetNumber(exercise: SessionExercise | undefined, restSetIdx: number | null): number | null {
  if (!exercise || restSetIdx === null) return null;
  const next = (exercise.sets ?? []).find((set, idx) => idx > restSetIdx && set.completed !== 1);
  return next?.setNumber ?? null;
}
