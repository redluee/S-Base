import Link from "next/link";
import { t } from "@/lib/lang";
import { formatNumberNl } from "@/app/workouts/number-input";
import { WorkoutIcon } from "@/app/workouts/templates/workout-icon";
import { sessionIcon } from "@/app/workouts/templates/template-meta";
import { formatSessionDuration, sessionElapsedSeconds } from "@/app/workouts/workout-time";

interface SummarySession {
  sessionId: number;
  templateId: number | null;
  templateIcon?: string | null;
  name: string | null;
  startedAt: string;
  completedAt: string | null;
  volume: number;
}

export function WorkoutSummaryCard({ session, dateLabel }: { session: SummarySession; dateLabel: string }) {
  const duration = session.completedAt ? formatSessionDuration(sessionElapsedSeconds(session, 0)) : null;

  return (
    <Link
      href={`/workouts/history/${session.sessionId}`}
      className="flex items-center gap-4 rounded-[1.75rem] bg-card px-4 py-4 min-h-[5.5rem] transition-colors hover:bg-white/[0.09] outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
    >
      <WorkoutIcon icon={sessionIcon(session)} className="size-11" />
      <span className="min-w-0 flex-1">
        <span className="block truncate font-medium text-foreground">{session.name || t("Workout Session")}</span>
        <span className="flex flex-wrap gap-x-1.5 text-sm text-muted-foreground tabular-nums">
          <span className="whitespace-nowrap">{dateLabel}
            {duration && <span aria-hidden="true"> ·</span>}
          </span>
          {duration && (
            <span className="whitespace-nowrap">
              <span className="sr-only">{t("Duration")}: </span>
              {duration}
            </span>
          )}
        </span>
      </span>
      <span className="shrink-0 text-right">
        <span className="block text-2xl font-medium text-brand tabular-nums leading-tight">
          {formatNumberNl(session.volume)}
          <span className="ml-1 text-xs font-semibold text-muted-foreground">KG</span>
        </span>
        <span className="block text-xs text-muted-foreground whitespace-nowrap">{t("Total volume")}</span>
      </span>
    </Link>
  );
}
