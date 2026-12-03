import type { ExerciseSuggestion } from "@backend/types/workout";
import { exerciseTagLabels } from "@/app/workouts/session/workout-exercise-card-utils";
import { formatNumberNl } from "@/app/workouts/number-input";
import { formatClock } from "@/app/workouts/duration";

type SuggestionContext = Pick<ExerciseSuggestion, "category" | "equipment" | "isAssisted" | "lastSets">;

function maxOf(values: Array<number | null | undefined>): number | null {
  const present = values.filter((value): value is number => value != null && value > 0);
  return present.length > 0 ? Math.max(...present) : null;
}

export function describeLastSets(lastSets: SuggestionContext["lastSets"] | null | undefined): string | null {
  const sets = lastSets ?? [];
  if (sets.length === 0) return null;
  const reps = maxOf(sets.map((set) => set.reps));
  const duration = maxOf(sets.map((set) => set.duration));
  const distance = maxOf(sets.map((set) => set.distance));
  const weight = maxOf(sets.map((set) => set.weight));
  const volume = reps != null ? String(reps) : duration != null ? formatClock(duration) : null;
  const parts: string[] = [];
  if (volume != null) parts.push(`${sets.length} × ${volume}`);
  if (distance != null) parts.push(`${formatNumberNl(distance)} km`);
  if (weight != null) parts.push(`${formatNumberNl(weight)} kg`);
  return parts.length > 0 ? parts.join(" · ") : null;
}

export function suggestionContext(suggestion: SuggestionContext): string {
  const tags = exerciseTagLabels(suggestion.category, suggestion.equipment, Boolean(suggestion.isAssisted));
  const last = describeLastSets(suggestion.lastSets);
  return (last ? [...tags, last] : tags).join(" · ");
}
