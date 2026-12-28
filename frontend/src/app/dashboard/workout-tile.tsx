"use client";

import { today } from "@backend/shared/dates";
import type { DashboardWorkout } from "@backend/types/dashboard";
import { LoaderCircle, type LucideIcon, Zap } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { templateIcon } from "@/app/workouts/templates/template-meta";
import { useStartTemplate } from "@/app/workouts/templates/use-start-template";
import { WORKOUT_ICON_COMPONENTS } from "@/app/workouts/templates/workout-icon";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import type { TileSize } from "./tile-layout";

/** Monday to Sunday; trained days are filled, today has a ring until it is trained. */
export function WeekDots({ week, className }: { week: DashboardWorkout["week"]; className?: string }) {
  const trained = week.filter((day) => day.count > 0).length;
  return (
    <span role="img" aria-label={t("dashboard.workout.weekLabel", { count: String(trained) })} className={cn("flex shrink-0 gap-1.5", className)}>
      {week.map((day) => (
        <span
          key={day.date}
          className={cn(
            "size-2.5 rounded-full",
            day.count > 0 ? "bg-(--module-color)" : "bg-white/12",
            day.date === today() && day.count === 0 && "ring-[1.5px] ring-(--module-color)",
          )}
        />
      ))}
    </span>
  );
}

function StartLabel({ icon: Icon, name, rows, busy }: { icon: LucideIcon; name: string; rows: boolean; busy?: boolean }) {
  const Shown = busy ? LoaderCircle : Icon;
  return (
    <>
      <Shown className={cn("size-4.5 shrink-0 lg:size-5", busy && "animate-spin")} aria-hidden="true" />
      <span className={cn("min-w-0 font-medium", rows ? "truncate text-sm lg:text-[0.9375rem]" : "line-clamp-2 text-xs leading-tight wrap-anywhere lg:text-[0.8125rem]")}>{name}</span>
    </>
  );
}

/** Starts a workout straight away: empty, or from one of the first two templates in the user's own order. */
export function WorkoutTile({ workout, size, header }: { workout: DashboardWorkout; size: TileSize; header: (extra?: ReactNode) => ReactNode }) {
  const { start, startingId, error, dialog } = useStartTemplate();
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
      {header(small ? undefined : <WeekDots week={workout.week} />)}
      {error && <InlineAlert className="mt-2">{error}</InlineAlert>}
      {small && <WeekDots week={workout.week} className="my-auto" />}
      <div className={cn("flex min-h-0 gap-2", small ? "" : rows ? "mt-5 flex-1 flex-col" : "mt-3 flex-1")}>
        <Link href="/workouts/session/quick" className={button(true)}>
          <StartLabel icon={Zap} name={t("Quick start")} rows={rows} />
        </Link>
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
    </>
  );
}
