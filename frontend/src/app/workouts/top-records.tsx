import Link from "next/link";
import type { ExerciseRecord } from "@backend/types/workout";
import { t } from "@/lib/lang";
import { recordDisplay } from "@/app/workouts/record-display";
import { historyDateLabel } from "@/app/workouts/workout-time";

export function TopRecords({ records }: { records: ExerciseRecord[] }) {
  if (records.length === 0) return null;

  return (
    <section aria-labelledby="top-records-heading" className="flex flex-col gap-3">
      <h2 id="top-records-heading" className="text-xl font-semibold text-foreground">
        {t("Personal records")}
      </h2>
      <ul className="grid grid-cols-2 gap-3 md:grid-cols-4">
        {records.map((record) => {
          const { value, unit, detail } = recordDisplay(record);
          return (
            <li key={record.exerciseName}>
              <Link
                href={`/workouts/exercises/${encodeURIComponent(record.exerciseName)}`}
                className="flex h-full flex-col justify-between gap-3 rounded-[1.75rem] bg-card px-4 py-4 transition-colors hover:bg-white/[0.09] outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                <span className="line-clamp-2 break-words text-sm font-medium text-foreground">
                  {record.exerciseName}
                </span>
                <span>
                  <span className="flex flex-wrap items-baseline gap-x-1 tabular-nums">
                    <span className="text-2xl font-medium leading-tight text-foreground">{value}</span>
                    {unit && <span className="text-xs font-semibold text-muted-foreground">{unit}</span>}
                    {detail && <span className="text-sm text-muted-foreground">{detail}</span>}
                  </span>
                  <span className="block text-xs text-muted-foreground">{historyDateLabel(record.startedAt)}</span>
                </span>
              </Link>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
