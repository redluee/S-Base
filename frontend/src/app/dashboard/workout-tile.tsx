"use client";

import { today } from "@backend/shared/dates";
import type { DashboardWorkout } from "@backend/types/dashboard";
import { Check, LoaderCircle, type LucideIcon, Plus, Zap } from "lucide-react";
import Link from "next/link";
import { type CSSProperties, type ReactNode, useState, useSyncExternalStore } from "react";
import { createPortal } from "react-dom";
import { templateIcon } from "@/app/workouts/templates/template-meta";
import { useStartTemplate } from "@/app/workouts/templates/use-start-template";
import { WORKOUT_ICON_COMPONENTS } from "@/app/workouts/templates/workout-icon";
import { SportIcon } from "@/components/sports/sport-icon";
import { SportSheet } from "@/components/sports/sport-sheet";
import { useSports } from "@/components/sports/use-sports";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import { moduleById } from "@/lib/modules";
import { cn } from "@/lib/utils";
import type { TileSize } from "./tile-layout";
import { WeekDots } from "./week-dots";
import { weekTotals } from "./week-logic";

function StartLabel({ icon: Icon, name, rows, busy }: { icon: LucideIcon; name: string; rows: boolean; busy?: boolean }) {
  const Shown = busy ? LoaderCircle : Icon;
  return (
    <>
      <Shown className={cn("size-4.5 shrink-0 lg:size-5", busy && "animate-spin")} aria-hidden="true" />
      <span className={cn("min-w-0 font-medium", rows ? "truncate text-sm lg:text-[0.9375rem]" : "line-clamp-2 text-xs leading-tight wrap-anywhere lg:text-[0.8125rem]")}>{name}</span>
    </>
  );
}

const subscribeNever = () => () => {};

/** Starts a workout straight away (empty, or from the first two templates) and logs a sport with one tap. */
export function WorkoutTile({ workout, size, header, onChanged }: {
  workout: DashboardWorkout;
  size: TileSize;
  header: (extra?: ReactNode) => ReactNode;
  onChanged: () => void;
}) {
  const { start, startingId, error, dialog } = useStartTemplate();
  const sport = useSports(onChanged);
  const [sheetOpen, setSheetOpen] = useState(false);
  const inBrowser = useSyncExternalStore(subscribeNever, () => true, () => false);
  const findSport = (sportId: number | null | undefined) => workout.sportList.find((entry) => entry.sportId === sportId);
  const loggedToday = findSport(workout.sports.findLast((entry) => entry.date === today())?.sportId);
  const shownSport = loggedToday ?? findSport(workout.lastSportId);
  const sportLabel = shownSport
    ? t(loggedToday ? "dashboard.sport.loggedToday" : "dashboard.sport.logToday", { name: shownSport.name })
    : t("dashboard.sport.add");
  const tapSport = () => {
    if (shownSport && !loggedToday) void sport.toggle(today(), shownSport.sportId, false);
    else setSheetOpen(true);
  };
  const totals = weekTotals(workout);
  const dots = (className?: string) => (
    <button
      type="button"
      onClick={() => setSheetOpen(true)}
      aria-label={t("dashboard.workout.weekLabel", { workouts: String(totals.workouts), sports: String(totals.sports) })}
      className={cn("pointer-events-auto flex min-h-11 shrink-0 cursor-pointer items-center rounded-full px-1.5 outline-none hover:bg-white/[0.07] focus-visible:ring-2 focus-visible:ring-white", className)}
    >
      <WeekDots workout={workout} />
    </button>
  );
  const small = size === "small";
  const rows = size !== "wide";
  const button = (primary: boolean) =>
    cn(
      "pointer-events-auto flex min-h-11 min-w-0 flex-1 cursor-pointer text-left transition-[background-color,transform] duration-150 outline-none active:scale-[0.97] focus-visible:ring-2 focus-visible:ring-white motion-reduce:active:scale-100",
      rows ? "items-center gap-3 px-4" : "flex-col justify-between gap-1 p-2 lg:p-3",
      small ? "max-h-12 justify-center gap-1.5 rounded-full px-2" : "rounded-2xl",
      primary ? "bg-(--module-color) text-zinc-950 hover:brightness-110" : "bg-white/[0.07] hover:bg-white/[0.12] [&_svg]:text-(--module-color)",
    );
  return (
    <>
      {header(small ? undefined : dots("-my-2 -mr-1.5"))}
      {(error ?? sport.error) && <InlineAlert className="mt-2">{error ?? sport.error}</InlineAlert>}
      {small && dots("my-auto -ml-1.5 self-start")}
      <div className={cn("flex min-h-0 gap-2", small ? "" : rows ? "mt-5 flex-1 flex-col" : "mt-3 flex-1")}>
        <div className={cn("flex min-w-0 gap-2", rows ? "flex-1" : "flex-[1_1_3.25rem]")}>
          <Link href="/workouts/session/quick" aria-label={t("Quick start")} className={button(true)}>
            <StartLabel icon={Zap} name={t(small ? "dashboard.workout.startShort" : "Quick start")} rows={rows} />
          </Link>
          <button
            type="button"
            onClick={tapSport}
            disabled={sport.busy}
            aria-label={sportLabel}
            title={sportLabel}
            className={cn(
              "pointer-events-auto flex min-h-11 w-11 shrink-0 cursor-pointer items-center justify-center outline-none transition-[background-color,transform] duration-150 active:scale-[0.97] focus-visible:ring-2 focus-visible:ring-white motion-reduce:active:scale-100",
              small ? "max-h-12 rounded-full" : "rounded-2xl",
              loggedToday ? "border-[1.5px] border-(--module-color)" : "bg-white/[0.07] hover:bg-white/[0.12]",
            )}
          >
            {sport.busy ? (
              <LoaderCircle className="size-5 animate-spin text-(--module-color)" aria-hidden="true" />
            ) : loggedToday ? (
              <Check className="size-5 text-(--module-color)" aria-hidden="true" />
            ) : shownSport ? (
              <SportIcon icon={shownSport.icon} className="size-5 text-(--module-color)" />
            ) : (
              <Plus className="size-5 text-(--module-color)" aria-hidden="true" />
            )}
          </button>
        </div>
        {!small &&
          workout.templates.map((template) => (
            <button
              key={template.templateId}
              type="button"
              onClick={() => start(template.templateId)}
              disabled={startingId !== null}
              aria-label={t("dashboard.workout.start", { name: template.name })}
              className={button(false)}
            >
              <StartLabel icon={WORKOUT_ICON_COMPONENTS[templateIcon(template)]} name={template.name} rows={rows} busy={startingId === template.templateId} />
            </button>
          ))}
      </div>
      {dialog}
      {inBrowser &&
        createPortal(
          <div className="contents" style={{ "--module-color": moduleById("workout").accentColor } as CSSProperties}>
            <SportSheet open={sheetOpen} onClose={() => setSheetOpen(false)} sports={workout.sportList} logs={workout.sports} actions={sport} />
          </div>,
          document.body,
        )}
    </>
  );
}
