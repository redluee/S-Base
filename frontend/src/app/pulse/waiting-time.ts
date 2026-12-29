import { t } from "@/lib/lang";

export function waitingTime(totalMinutes: number): string {
  const hours = String(Math.floor(totalMinutes / 60));
  const minutes = String(totalMinutes % 60);
  if (hours === "0") return t("pulse.shutdown.minutes", { minutes });
  if (minutes === "0") return t("pulse.shutdown.hours", { hours });
  return t("pulse.shutdown.hoursMinutes", { hours, minutes });
}
