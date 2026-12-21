"use client";

import { X } from "lucide-react";
import type { NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatNumber, habitStats, type HabitStats, type StatsDay } from "./habit-stats";
import { nowMs } from "./action-helpers";
import { useStore } from "./store-context";

type Habit = NotesItemOf<"habit">;

const dayLabel = (date: string) =>
  new Date(`${date}T12:00:00Z`).toLocaleDateString("nl-NL", { day: "numeric", month: "short", timeZone: "UTC" });

const daysText = (count: number) => (count === 1 ? t("notes.habitStats.day") : t("notes.habitStats.days", { count: String(count) }));

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg bg-foreground/[0.04] px-3 py-2">
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="mt-0.5 text-base font-medium tabular-nums">{value}</dd>
    </div>
  );
}

function maxValue(habit: Habit, days: StatsDay[]): number {
  const target = habit.data.dailyTarget;
  if (target !== null && target > 0) return target;
  return Math.max(...days.map((d) => d.value), 0);
}

function cellLabel(habit: Habit, day: StatsDay, unit: string): string {
  const date = dayLabel(day.date);
  if (day.beforeStart) return t("notes.habitStats.cellBefore", { date });
  if (habit.data.kind === "number" && day.value > 0) return t("notes.habitStats.cellValue", { date, value: `${formatNumber(day.value)}${unit}` });
  return t(day.done ? "notes.habitStats.cellDone" : "notes.habitStats.cellOpen", { date });
}

function Grid({ habit, stats }: { habit: Habit; stats: HabitStats }) {
  const isNumber = habit.data.kind === "number";
  const max = maxValue(habit, stats.days);
  const unit = habit.data.unit ? ` ${habit.data.unit}` : "";
  return (
    <ul aria-label={t("notes.habitStats.gridLabel")} className="grid grid-cols-10 gap-1.5 sm:grid-cols-[repeat(15,minmax(0,1fr))]">
      {stats.days.map((day) => {
        const strength = isNumber ? (max > 0 ? Math.min(day.value / max, 1) : 0) : day.done ? 1 : 0;
        return (
          <li
            key={day.date}
            title={cellLabel(habit, day, unit)}
            aria-label={cellLabel(habit, day, unit)}
            className={cn("aspect-square rounded-md", day.beforeStart ? "border border-dashed border-foreground/10" : "bg-foreground/[0.06]")}
          >
            {strength > 0 ? (
              <span className="block size-full rounded-md bg-foreground" style={{ opacity: 0.25 + 0.6 * strength }} />
            ) : null}
          </li>
        );
      })}
    </ul>
  );
}

export function HabitStatsPanel({ habit, onClose }: { habit: Habit; onClose: () => void }) {
  const store = useStore();
  const stats = habitStats(habit, store.items.values(), nowMs());
  const isNumber = habit.data.kind === "number";
  const unit = habit.data.unit ? ` ${habit.data.unit}` : "";
  const target = habit.data.dailyTarget;
  return (
    <section aria-label={`${habit.data.name}: ${t("notes.habitStats.title")}`} className="flex flex-col gap-3 rounded-xl bg-card p-3">
      <header className="flex items-start gap-2">
        <div className="min-w-0 flex-1 py-2">
          <p className="truncate text-sm font-medium">{habit.data.name}</p>
          <p className="text-xs text-muted-foreground">
            {t("notes.habitStats.title")}
            {isNumber && target !== null && target > 0 ? ` · ${t("notes.habitStats.target", { target: `${formatNumber(target)}${unit}` })}` : ""}
          </p>
        </div>
        <button type="button" onClick={onClose} aria-label={t("notes.habitStats.close")} className="grid size-11 shrink-0 place-items-center rounded-lg text-muted-foreground hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand">
          <X className="size-4" aria-hidden="true" />
        </button>
      </header>
      <Grid habit={habit} stats={stats} />
      {isNumber ? <p className="text-xs text-muted-foreground">{t("notes.habitStats.legendNumber")}</p> : null}
      {stats.completed === 0 && stats.total === 0 ? <p className="text-sm text-muted-foreground">{t("notes.habitStats.noData")}</p> : null}
      <dl className="grid grid-cols-2 gap-2">
        <Stat label={t("notes.habitStats.currentStreak")} value={daysText(stats.currentStreak)} />
        <Stat label={t("notes.habitStats.longestStreak")} value={daysText(stats.longestStreak)} />
        <Stat label={t("notes.habitStats.rate")} value={`${stats.rate}% · ${t("notes.habitStats.rateValue", { done: String(stats.completed), tracked: String(stats.tracked) })}`} />
        {isNumber ? (
          <>
            <Stat label={t("notes.habitStats.average")} value={stats.average === null ? "-" : `${formatNumber(stats.average)}${unit}`} />
            <Stat label={t("notes.habitStats.total")} value={`${formatNumber(stats.total)}${unit}`} />
          </>
        ) : null}
      </dl>
    </section>
  );
}
