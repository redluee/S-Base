"use client";

import { today } from "@backend/shared/dates";
import { type Sport, SPORTS } from "@backend/shared/workout";
import type { DashboardWorkout } from "@backend/types/dashboard";
import { useState } from "react";
import { BottomSheet } from "@/components/motion/bottom-sheet";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { SPORT_ICONS } from "./sport-icons";
import { DayMark } from "./week-dots";
import { lastDays } from "./week-logic";

const CHOICE = "flex min-h-11 cursor-pointer items-center rounded-xl outline-none transition-colors focus-visible:ring-2 focus-visible:ring-white";
const PICKED = "bg-(--module-color) text-zinc-950";
const IDLE = "bg-white/[0.07] hover:bg-white/[0.12]";

/** Logs or removes sports for any of the last seven days; a tap on a picked sport removes it. */
export function SportSheet({ open, onClose, sports, busy, error, onToggle }: {
  open: boolean;
  onClose: () => void;
  sports: DashboardWorkout["sports"];
  busy: boolean;
  error: string | null;
  onToggle: (date: string, sport: Sport, logged: boolean) => void;
}) {
  const now = today();
  const [picked, setPicked] = useState<string | null>(null);
  const days = lastDays(now, 7);
  const date = picked && days.includes(picked) ? picked : now;
  const logged = new Set(sports.filter((entry) => entry.date === date).map((entry) => entry.sport));
  const close = () => {
    setPicked(null);
    onClose();
  };
  return (
    <BottomSheet
      open={open}
      onClose={close}
      label={t("dashboard.sport.add")}
      header={<h2 className="px-4 pt-1 pb-3 text-base font-medium">{t("dashboard.sport.add")}</h2>}
      centered
    >
      <div className="flex flex-col gap-4 overflow-y-auto px-4 pb-1">
        {error && <InlineAlert>{error}</InlineAlert>}
        <div role="group" aria-label={t("dashboard.sport.day")} className="grid grid-cols-7 gap-1">
          {days.map((day) => {
            const noon = new Date(`${day}T12:00:00Z`);
            return (
              <button
                key={day}
                type="button"
                aria-pressed={day === date}
                aria-label={noon.toLocaleDateString("nl-NL", { weekday: "long", day: "numeric", month: "long", timeZone: "UTC" })}
                onClick={() => setPicked(day)}
                className={cn(CHOICE, "min-h-14 flex-col justify-center gap-0.5 text-xs", day === date ? PICKED : IDLE)}
              >
                <span aria-hidden="true">{noon.toLocaleDateString("nl-NL", { weekday: "short", timeZone: "UTC" })}</span>
                <span aria-hidden="true" className="text-sm font-medium tabular-nums">{noon.getUTCDate()}</span>
              </button>
            );
          })}
        </div>
        <div role="group" aria-label={t("dashboard.sport.which")} className="grid grid-cols-2 gap-2 sm:grid-cols-3">
          {SPORTS.map((sport) => {
            const Icon = SPORT_ICONS[sport];
            const on = logged.has(sport);
            return (
              <button
                key={sport}
                type="button"
                aria-pressed={on}
                disabled={busy}
                onClick={() => onToggle(date, sport, on)}
                className={cn(CHOICE, "gap-3 px-3 text-sm font-medium", on ? PICKED : IDLE)}
              >
                <Icon className="size-4.5 shrink-0" aria-hidden="true" />
                <span className="truncate">{t(`workout.sport.${sport}`)}</span>
              </button>
            );
          })}
        </div>
        <ul className="flex flex-wrap gap-x-5 gap-y-1 text-xs text-muted-foreground">
          {(["workout", "sport", "both", "rest"] as const).map((kind) => (
            <li key={kind} className="flex items-center gap-1.5">
              <DayMark kind={kind} />
              {kind === "both" ? `${t("dashboard.sport.workout")} + ${t("dashboard.sport.which")}` : t(kind === "sport" ? "dashboard.sport.which" : `dashboard.sport.${kind}`)}
            </li>
          ))}
        </ul>
      </div>
    </BottomSheet>
  );
}
