import { normalizeEquipment, trackingKind } from "@backend/shared/workout";
import type { SessionExercise, SessionSet } from "@backend/types/shared";
import { formatClock } from "@/app/workouts/duration";
import { formatNumberNl } from "@/app/workouts/number-input";
import { t } from "@/lib/lang";

export interface SetDisplay {
  value: string;
  details: string[];
}

const present = (value: number | null | undefined): value is number => value != null && value > 0;

function weightLabel(set: SessionSet, exercise: SessionExercise): string | null {
  if (!set.weight) return null;
  const kilos = `${formatNumberNl(Math.abs(set.weight))} kg`;
  const kind = trackingKind(exercise.category);
  const added = (kind === "bodyweight" || kind === "isometric") && !exercise.isAssisted && set.weight > 0;
  return added ? `+${kilos}` : kilos;
}

/** What was done in one set: the figure that counts for this kind of exercise, and the rest as details. */
export function setDisplay(set: SessionSet, exercise: SessionExercise): SetDisplay {
  const details: string[] = [];
  const weight = weightLabel(set, exercise);
  const time = present(set.duration) ? formatClock(set.duration) : null;
  const distance = present(set.distance) ? `${formatNumberNl(set.distance)} km` : null;
  let value: string;

  if (distance) {
    value = distance;
    if (time) details.push(time);
    if (weight) details.push(weight);
  } else if (present(set.reps)) {
    value = weight ? `${weight} × ${set.reps}` : `${set.reps} ${t("reps")}`;
    if (time) details.push(time);
  } else if (time) {
    value = time;
    if (weight) details.push(weight);
  } else {
    value = weight ?? "—";
  }

  if (present(set.heartRate)) details.push(`${set.heartRate} bpm`);
  if (present(set.rpe)) details.push(`RPE ${formatNumberNl(set.rpe)}`);
  return { value, details };
}

export function equipmentLabels(equipment: string | null | undefined): string[] {
  return (equipment ?? "")
    .split(",")
    .map(normalizeEquipment)
    .filter((item) => item !== null);
}
