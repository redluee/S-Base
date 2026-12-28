import type { ExerciseRecord } from "@backend/types/workout";
import { t } from "@/lib/lang";
import { formatClock } from "@/app/workouts/duration";
import { formatNumberNl } from "@/app/workouts/number-input";

export function recordDisplay(record: ExerciseRecord): { value: string; unit: string | null; detail: string | null } {
  const reps = record.reps ? `× ${record.reps}` : null;
  switch (record.type) {
    case "weight":
      return { value: formatNumberNl(record.value), unit: "kg", detail: reps };
    case "assistance":
      return { value: formatNumberNl(record.value), unit: "kg", detail: t("workout.recordAssistance") };
    case "distance":
      return { value: formatNumberNl(record.value), unit: "km", detail: null };
    case "duration":
      return { value: formatClock(record.value), unit: null, detail: null };
    case "reps":
      return { value: formatNumberNl(record.value), unit: t("reps"), detail: null };
  }
}
