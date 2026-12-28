import Link from "next/link";
import type { WorkoutRecord } from "@backend/types/workout";
import { t } from "@/lib/lang";
import { formatNumberNl } from "@/app/workouts/number-input";
import { formatSessionDuration, historyDateLabel } from "@/app/workouts/workout-time";

export function WorkoutRecords({ records }: { records: WorkoutRecord[] }) {
  if (records.length === 0) return null;

  return (
    <section aria-labelledby="workout-records-heading" className="flex flex-col gap-3">
      <h2 id="workout-records-heading" className="text-xl font-semibold text-foreground">
        {t("Personal records")}
      </h2>
      <ul className="grid grid-cols-2 gap-3 md:grid-cols-4">
        {records.map((record) => (
          <li key={record.type} className="min-w-0">
            <Link
              href={`/workouts/history/${record.sessionId}`}
              className="flex h-full flex-col justify-between gap-3 rounded-[1.75rem] bg-card px-4 py-4 transition-colors hover:bg-white/[0.09] outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              <span className="text-sm font-medium text-foreground">{t(`workout.record.${record.type}`)}</span>
              <span className="min-w-0">
                <span className="block text-2xl font-medium leading-tight text-foreground tabular-nums">
                  {record.type === "duration" ? formatSessionDuration(record.value) : formatNumberNl(record.value)}
                  {record.type === "volume" && (
                    <span className="ml-1 text-xs font-semibold text-muted-foreground">KG</span>
                  )}
                </span>
                <span className="mt-1 block truncate text-xs text-muted-foreground">
                  {record.sessionName || t("Workout Session")}
                </span>
                <span className="block text-xs text-muted-foreground">{historyDateLabel(record.startedAt)}</span>
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
