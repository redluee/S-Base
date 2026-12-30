"use client";

import { today } from "@backend/shared/dates";
import type { ActivityHistory } from "@backend/types/workout";
import { Dumbbell, Settings2 } from "lucide-react";
import { useRouter } from "next/navigation";
import { type CSSProperties, useState } from "react";
import { formatDay } from "@/components/sports/days";
import { SportIcon } from "@/components/sports/sport-icon";
import { SportSheet } from "@/components/sports/sport-sheet";
import { useSports } from "@/components/sports/use-sports";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { t } from "@/lib/lang";
import { moduleById } from "@/lib/modules";
import {
  type ActivityFilter,
  type ActivityRange,
  dayKindFor,
  groupByDay,
  weekColumns,
  weeklyCounts,
  weekStreaks,
  yearsWithActivity,
} from "./activity-logic";
import { LegendCell } from "./day-cell";
import { DayPanel } from "./day-panel";
import { type Lane, RhythmLanes } from "./rhythm-lanes";
import { YearGrid } from "./year-grid";

const CARD = "rounded-[1.75rem] bg-card p-4 ring-1 ring-white/[0.06]";

export function ActivityClient({ history }: { history: ActivityHistory }) {
  const router = useRouter();
  const actions = useSports(() => router.refresh());
  const now = today();
  const [range, setRange] = useState<ActivityRange>("recent");
  const [filter, setFilter] = useState<ActivityFilter>("all");
  const [picked, setPicked] = useState(now);
  const [managing, setManaging] = useState(false);

  const days = groupByDay(history);
  const columns = weekColumns(range, now);
  const dates = columns.flat().filter((date): date is string => date !== null);
  const selected = dates.includes(picked) ? picked : dates[dates.length - 1];
  const active = typeof filter === "number" && !history.sports.some((sport) => sport.sportId === filter) ? "all" : filter;

  const inRange = dates.flatMap((date) => days.get(date) ?? []);
  const figures = [
    { label: t("workout.activity.activeDays"), value: dates.filter((date) => dayKindFor(days.get(date), active) !== "rest").length },
    { label: t("Workouts"), value: active === "all" || active === "workout" ? inRange.reduce((sum, day) => sum + day.workouts.length, 0) : 0 },
    { label: t("workout.activity.sportCount"), value: inRange.flatMap((day) => day.sportIds).filter((id) => active === "all" || id === active).length },
  ];
  const streak = weekStreaks(days, active, now);

  const lane = (key: Lane["filter"], name: string, icon: Lane["icon"]): Lane => {
    const weeks = weeklyCounts(columns, days, key);
    return { filter: key, name, icon, weeks, total: weeks.reduce((sum, count) => sum + count, 0) };
  };
  const lanes = [
    lane("workout", t("dashboard.sport.workout"), <Dumbbell className="size-5" aria-hidden="true" />),
    ...history.sports.map((sport) => lane(sport.sportId, sport.name, <SportIcon icon={sport.icon} className="size-5" />)),
  ]
    .filter((entry) => entry.total > 0 || entry.filter === active)
    .sort((a, b) => b.total - a.total);

  const describe = (date: string) => {
    const day = days.get(date);
    const names = [
      ...(day?.workouts.length ? [t("dashboard.sport.workout")] : []),
      ...history.sports.filter((sport) => day?.sportIds.includes(sport.sportId)).map((sport) => sport.name),
    ];
    return `${formatDay(date, { day: "numeric", month: "long", year: "numeric" })}: ${names.join(", ") || t("dashboard.sport.rest")}`;
  };

  return (
    <div className="flex flex-col gap-4" style={{ "--module-color": moduleById("workout").accentColor } as CSSProperties}>
      {actions.error && !managing && <InlineAlert>{actions.error}</InlineAlert>}
      <dl className={`${CARD} grid grid-cols-2 gap-4 sm:grid-cols-4`}>
        {figures.map((figure) => (
          <div key={figure.label} className="flex flex-col-reverse">
            <dt className="text-xs text-muted-foreground">{figure.label}</dt>
            <dd className="text-2xl font-medium tabular-nums">{figure.value}</dd>
          </div>
        ))}
        <div className="flex flex-col-reverse">
          <dt className="text-xs text-muted-foreground">{t("workout.activity.streak", { longest: String(streak.longest) })}</dt>
          <dd className="text-2xl font-medium tabular-nums">{streak.current}</dd>
        </div>
      </dl>

      <section className={`${CARD} flex flex-col gap-3`}>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <select
            aria-label={t("workout.activity.period")}
            value={String(range)}
            onChange={(event) => setRange(event.target.value === "recent" ? "recent" : Number(event.target.value))}
            className="h-9 cursor-pointer rounded-lg border border-input bg-card px-2 text-sm outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
          >
            <option value="recent">{t("workout.activity.recent")}</option>
            {yearsWithActivity(days, now).map((year) => (
              <option key={year} value={year}>{year}</option>
            ))}
          </select>
          {active !== "all" && (
            <Button variant="ghost" onClick={() => setFilter("all")} className="min-h-11">
              {t("workout.activity.showAll")}
            </Button>
          )}
        </div>
        <YearGrid
          columns={columns}
          selected={selected}
          today={now}
          kindOf={(date) => dayKindFor(days.get(date), active)}
          describe={describe}
          onSelect={setPicked}
        />
        <ul className="flex flex-wrap gap-x-5 gap-y-1 text-xs text-muted-foreground">
          {(["workout", "sport", "both", "rest"] as const).map((kind) => (
            <li key={kind} className="flex items-center gap-1.5">
              <LegendCell kind={kind} />
              {kind === "both" ? `${t("dashboard.sport.workout")} + ${t("dashboard.sport.which")}` : t(kind === "sport" ? "dashboard.sport.which" : `dashboard.sport.${kind}`)}
            </li>
          ))}
        </ul>
      </section>

      <DayPanel
        date={selected}
        today={now}
        first={dates[0]}
        day={days.get(selected)}
        sports={history.sports}
        busy={actions.busy}
        onSelect={setPicked}
        onToggle={(sportId, logged) => void actions.toggle(selected, sportId, logged)}
        onAdd={() => setManaging(true)}
      />

      <section className={`${CARD} flex flex-col gap-3`}>
        <div className="flex items-center justify-between gap-2">
          <h2 className="px-1 text-base font-medium">{t("workout.activity.rhythm")}</h2>
          <Button variant="ghost" onClick={() => setManaging(true)} className="min-h-11 gap-2">
            <Settings2 className="size-4" aria-hidden="true" />
            {t("workout.sports.manage")}
          </Button>
        </div>
        {lanes.length === 0 ? (
          <p className="px-1 pb-2 text-sm text-muted-foreground">{t("workout.activity.empty")}</p>
        ) : (
          <RhythmLanes lanes={lanes} filter={active} onFilter={setFilter} />
        )}
      </section>

      <SportSheet open={managing} onClose={() => setManaging(false)} sports={history.sports} logs={history.sportDays} actions={actions} manage />
    </div>
  );
}
