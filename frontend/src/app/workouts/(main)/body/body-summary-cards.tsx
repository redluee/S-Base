import { t } from "@/lib/lang";
import { formatNumberNl } from "@/app/workouts/number-input";
import { formatMeasurementDate, type Measurement } from "./body-utils";

export function BodySummaryCards({
  latestLog,
  latestBmi,
  logCount,
}: {
  latestLog: Measurement | null;
  latestBmi: number | null;
  logCount: number;
}) {
  return (
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 sm:gap-4 mb-8">
          <div className="rounded-[1.75rem] bg-card p-4 sm:p-5 ring-1 ring-white/[0.06] flex flex-col justify-center min-h-[100px] min-w-0">
            <span className="text-xs text-muted-foreground font-medium uppercase tracking-wider truncate">{t("Weight")}</span>
            <span className="text-2xl sm:text-3xl font-medium text-brand tabular-nums mt-1 truncate">
              {latestLog?.weight ? `${formatNumberNl(latestLog.weight)} kg` : "-"}
            </span>
            <span className="text-xs text-muted-foreground mt-1 truncate">
              {latestLog ? formatMeasurementDate(latestLog.date) : t("No measurements")}
            </span>
          </div>

          <div className="rounded-[1.75rem] bg-card p-4 sm:p-5 ring-1 ring-white/[0.06] flex flex-col justify-center min-h-[100px] min-w-0">
            <span className="text-xs text-muted-foreground font-medium uppercase tracking-wider truncate">{t("Body Fat")}</span>
            <span className="text-2xl sm:text-3xl font-medium text-foreground tabular-nums mt-1 truncate">
              {latestLog?.bodyFat ? `${formatNumberNl(latestLog.bodyFat)}%` : "-"}
            </span>
            <span className="text-xs text-muted-foreground mt-1 truncate">
              {latestLog?.fatMass ? `${formatNumberNl(latestLog.fatMass)} kg ${t("fat mass")}` : t("No data")}
            </span>
          </div>

          <div className="rounded-[1.75rem] bg-card p-4 sm:p-5 ring-1 ring-white/[0.06] flex flex-col justify-center min-h-[100px] min-w-0">
            <span className="text-xs text-muted-foreground font-medium uppercase tracking-wider truncate">{t("Skeletal Muscle")}</span>
            <span className="text-2xl sm:text-3xl font-medium text-foreground tabular-nums mt-1 truncate">
              {latestLog?.skeletalMuscle ? `${formatNumberNl(latestLog.skeletalMuscle)} kg` : "-"}
            </span>
            <span className="text-xs text-muted-foreground mt-1 truncate">
              {latestLog?.skeletalMuscle && latestLog?.weight ? `${formatNumberNl((latestLog.skeletalMuscle / latestLog.weight) * 100, 1)}%` : t("Skeletal muscle mass")}
            </span>
          </div>

          <div className="rounded-[1.75rem] bg-card p-4 sm:p-5 ring-1 ring-white/[0.06] flex flex-col justify-center min-h-[100px] min-w-0">
            <span className="text-xs text-muted-foreground font-medium uppercase tracking-wider truncate">BMI</span>
            <span className="text-2xl sm:text-3xl font-medium text-foreground tabular-nums mt-1 truncate">
              {latestBmi !== null ? formatNumberNl(latestBmi, 1) : "-"}
            </span>
            <span className="text-xs text-muted-foreground mt-1 truncate">
              {logCount} {logCount === 1 ? t("measurement logged") : t("measurements logged")}
            </span>
          </div>
        </div>
  );
}
