import { cn } from "@/lib/utils";
import { t } from "@/lib/lang";
import type { WorkoutStatsSummary } from "@backend/types/workout";
import { WorkoutSummaryCard } from "@/app/workouts/workout-summary-card";
import { daysAgoLabel } from "@/app/workouts/workout-time";

export function LastWorkoutCard({ stats, className }: { stats: WorkoutStatsSummary; className?: string }) {
  const last = stats.lastWorkout;

  return (
    <section aria-labelledby="last-workout-heading" className={cn("flex flex-col gap-3", className)}>
      <div className="flex items-baseline justify-between gap-3">
        <h2 id="last-workout-heading" className="text-xl font-semibold text-foreground">
          {t("Last workout")}
        </h2>
        <span className="text-xs text-muted-foreground tabular-nums">
          {t("{count} workouts", { count: String(stats.totalWorkouts) })}
        </span>
      </div>
      {last ? (
        <WorkoutSummaryCard session={last} dateLabel={daysAgoLabel(stats.daysAgo)} />
      ) : (
        <div className="rounded-[1.75rem] bg-card px-5 py-6 text-sm text-muted-foreground">
          {t("No workouts yet. Start your first one.")}
        </div>
      )}
    </section>
  );
}
