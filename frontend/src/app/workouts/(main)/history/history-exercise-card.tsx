import type { PersonalRecord, SessionExercise } from "@backend/types/shared";
import { ChevronRight, Trophy } from "lucide-react";
import Link from "next/link";
import { equipmentLabels, setDisplay } from "@/app/workouts/(main)/history/set-display";
import { formatVolumeNl } from "@/app/workouts/number-input";
import { formatPersonalRecord } from "@/app/workouts/session/personal-records";
import { exerciseVolume } from "@/app/workouts/session/workout-session-helpers";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

export function HistoryExerciseCard({ exercise, records }: { exercise: SessionExercise; records: PersonalRecord[] }) {
  const sets = exercise.sets ?? [];
  const volume = exerciseVolume(exercise);
  const perSide = exercise.perSide ?? exercise.templateExercise?.perSide;
  const meta = [
    ...equipmentLabels(exercise.equipment).map((item) => t(item)),
    exercise.isAssisted ? t("Assisted") : null,
    perSide ? t("Per side") : null,
  ].filter(Boolean);

  return (
    <li className="rounded-[1.75rem] bg-card p-4 sm:p-5">
      <div className="flex items-start justify-between gap-4">
        <div className="min-w-0">
          <h2 className="text-base font-medium text-foreground sm:text-lg">
            <Link
              href={`/workouts/exercises/${encodeURIComponent(exercise.exerciseName)}`}
              className="group -my-2 inline-flex min-h-11 items-center gap-1 rounded-lg outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              <span className="min-w-0 wrap-anywhere">{exercise.exerciseName}</span>
              <ChevronRight
                className="size-4 text-muted-foreground transition-colors group-hover:text-foreground"
                aria-hidden="true"
              />
            </Link>
          </h2>
          {meta.length > 0 && <p className="mt-0.5 text-xs text-muted-foreground">{meta.join(" · ")}</p>}
        </div>
        {volume > 0 && (
          <p className="shrink-0 pt-0.5 text-base font-medium whitespace-nowrap text-foreground tabular-nums">
            <span className="sr-only">{t("Total volume")}: </span>
            {formatVolumeNl(volume)} <span className="text-xs font-normal text-muted-foreground">kg</span>
          </p>
        )}
      </div>

      {sets.length > 0 && (
        <ol className="mt-3 grid grid-cols-2 gap-2 sm:grid-cols-3 md:grid-cols-4">
          {sets.map((set, index) => {
            const { value, details } = setDisplay(set, exercise);
            const done = set.completed === 1;
            const caption = [`${t("Set")} ${set.setNumber}`, ...(done ? details : [t("Not completed")])];
            return (
              <li
                key={set.setId ?? index}
                className={cn("rounded-2xl px-3 py-2.5", done ? "bg-white/[0.06]" : "border border-dashed border-white/15")}
              >
                <p className={cn("font-medium tabular-nums", done ? "text-foreground" : "text-muted-foreground")}>{value}</p>
                <p className="mt-0.5 text-xs text-muted-foreground tabular-nums">{caption.join(" · ")}</p>
              </li>
            );
          })}
        </ol>
      )}

      {records.length > 0 && <HistoryRecords records={records} className="mt-3" />}
    </li>
  );
}

/** Records in one place each: those of an exercise with that exercise, those of the workout at the top. */
export function HistoryRecords({ records, className }: { records: PersonalRecord[]; className?: string }) {
  return (
    <ul aria-label={t("Records set in this workout")} className={cn("flex flex-col gap-1.5", className)}>
      {records.map((record) => {
        const { label, value } = formatPersonalRecord({ ...record, exerciseName: undefined });
        return (
          <li key={record.type} className="flex items-start gap-2 text-sm">
            <Trophy className="mt-0.5 size-4 text-brand" aria-hidden="true" />
            <span className="min-w-0">
              <span className="text-muted-foreground">{label}</span>{" "}
              <span className="font-medium text-foreground tabular-nums">{value}</span>
            </span>
          </li>
        );
      })}
    </ul>
  );
}
