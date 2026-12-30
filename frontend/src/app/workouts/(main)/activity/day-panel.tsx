import { SPORT_BACKDATE_DAYS } from "@backend/shared/workout";
import { daysBetween } from "@backend/shared/dates";
import type { Sport } from "@backend/types/workout";
import { ChevronLeft, ChevronRight, Dumbbell } from "lucide-react";
import Link from "next/link";
import { addDays, formatDay } from "@/components/sports/days";
import { SportIcon } from "@/components/sports/sport-icon";
import { SportToggles } from "@/components/sports/sport-toggles";
import { t } from "@/lib/lang";
import type { ActivityDay } from "./activity-logic";

const STEP =
  "flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full bg-white/[0.06] outline-none hover:bg-white/10 focus-visible:ring-2 focus-visible:ring-white disabled:cursor-default disabled:opacity-30";

/** What happened on the chosen day; recent days can still be corrected here. */
export function DayPanel({ date, today, first, day, sports, busy, onSelect, onToggle, onAdd }: {
  date: string;
  today: string;
  first: string;
  day: ActivityDay | undefined;
  sports: Sport[];
  busy: boolean;
  onSelect: (date: string) => void;
  onToggle: (sportId: number, logged: boolean) => void;
  onAdd: () => void;
}) {
  const logged = new Set(day?.sportIds);
  const editable = daysBetween(date, today) <= SPORT_BACKDATE_DAYS;
  const shown = sports.filter((sport) => logged.has(sport.sportId) || (editable && !sport.hidden));
  const label = formatDay(date, { weekday: "long", day: "numeric", month: "long", year: "numeric" });
  return (
    <section aria-label={label} className="flex flex-col gap-3 border-t border-white/[0.06] pt-4">
      <div className="flex items-center gap-2">
        <button type="button" className={STEP} aria-label={t("workout.activity.previousDay")} disabled={date <= first} onClick={() => onSelect(addDays(date, -1))}>
          <ChevronLeft className="size-4" aria-hidden="true" />
        </button>
        <h2 aria-live="polite" className="min-w-0 flex-1 text-center text-base font-medium first-letter:uppercase">{label}</h2>
        <button type="button" className={STEP} aria-label={t("workout.activity.nextDay")} disabled={date >= today} onClick={() => onSelect(addDays(date, 1))}>
          <ChevronRight className="size-4" aria-hidden="true" />
        </button>
      </div>
      {day?.workouts.map((workout) => (
        <Link
          key={workout.sessionId}
          href={`/workouts/history/${workout.sessionId}`}
          className="flex min-h-11 items-center gap-3 rounded-xl bg-white/[0.07] px-3 text-sm font-medium outline-none transition-colors hover:bg-white/[0.12] focus-visible:ring-2 focus-visible:ring-white"
        >
          <Dumbbell className="size-5 shrink-0 text-(--module-color)" aria-hidden="true" />
          <span className="min-w-0 flex-1 truncate">{workout.name ?? t("dashboard.sport.workout")}</span>
          <ChevronRight className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
        </Link>
      ))}
      {editable ? (
        <SportToggles sports={shown} logged={logged} busy={busy} onPick={(sport, on) => onToggle(sport.sportId, on)} onAdd={onAdd} />
      ) : (
        <ul className="flex flex-wrap gap-2">
          {shown.map((sport) => (
            <li key={sport.sportId} className="flex min-h-11 items-center gap-2 rounded-xl bg-white/[0.07] px-3 text-sm font-medium">
              <SportIcon icon={sport.icon} className="size-5 text-(--module-color)" />
              {sport.name}
            </li>
          ))}
        </ul>
      )}
      {!editable && shown.length === 0 && !day?.workouts.length && (
        <p className="text-center text-sm text-muted-foreground">{t("workout.activity.nothing")}</p>
      )}
    </section>
  );
}
