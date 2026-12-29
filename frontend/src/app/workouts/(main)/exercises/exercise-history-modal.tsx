"use client";

import { useState, useEffect } from "react";
import { X } from "lucide-react";
import { api } from "@/lib/api";
import { t } from "@/lib/lang";
import { ModalOverlay } from "@/components/ui/modal-overlay";
import { InlineAlert } from "@/components/ui/inline-alert";
import { formatNumberNl, formatVolumeNl } from "@/app/workouts/number-input";
import { formatMinutesSeconds } from "@/app/workouts/duration";
import { ProgressChart } from "@/app/workouts/(main)/exercises/progress-chart";
import {
  bestSet,
  doneSets,
  formatSet,
  sessionVolume,
  statModeFor,
  timePositions,
  topValue,
  type StatMode,
} from "@/app/workouts/(main)/exercises/progress-stats";
import { parseDateString } from "@backend/shared/dates";
import type { ExerciseProgressData, ExerciseProgressSession } from "@backend/types/workout";

interface ExerciseHistoryModalProps {
  exerciseName: string;
  equipment?: string;
  onClose: () => void;
}

const EARLIER_LIMIT = 4;

function formatDate(iso: string, options: Intl.DateTimeFormatOptions) {
  return parseDateString(iso).toLocaleDateString("nl-NL", options);
}

function daysAgo(iso: string) {
  const day = (date: Date) => Date.UTC(date.getFullYear(), date.getMonth(), date.getDate());
  const days = Math.round((day(new Date()) - day(parseDateString(iso))) / 86_400_000);
  if (days <= 0) return t("Today");
  if (days === 1) return t("Yesterday");
  return t("{count} days ago", { count: String(days) });
}

function formatTop(value: number, mode: StatMode) {
  if (mode === "weight") return `${formatNumberNl(value)} kg`;
  if (mode === "reps") return `${value} ${t("reps")}`;
  return formatMinutesSeconds(value);
}

export function ExerciseHistoryModal({ exerciseName, equipment, onClose }: ExerciseHistoryModalProps) {
  const [data, setData] = useState<ExerciseProgressData | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    async function loadHistory() {
      setData(null);
      setLoadError(null);
      try {
        const result = await api.workouts.exercises.progress(exerciseName, equipment);
        if (active) setData(result);
      } catch (err) {
        console.error("Failed to load history for exercise", err);
        if (active) setLoadError(t("Loading history failed. Try again."));
      }
    }
    loadHistory();
    return () => {
      active = false;
    };
  }, [exerciseName, equipment]);

  return (
    <ModalOverlay
      open
      onClose={onClose}
      label={t("History for {name}", { name: exerciseName })}
      className="items-end p-0 sm:items-center sm:p-4"
      popupClassName="w-full max-w-lg"
    >
      <div className="flex max-h-[88dvh] flex-col rounded-t-[2rem] bg-card ring-1 ring-foreground/10 sm:max-h-[85vh] sm:rounded-[2rem]">
        <header className="flex items-start justify-between gap-3 px-5 pt-5 pb-3">
          <div className="min-w-0">
            <h2 className="break-words text-xl font-semibold text-foreground">{exerciseName}</h2>
            <p className="text-sm text-muted-foreground">
              {equipment && equipment !== "none" ? `${t(equipment)} · ` : ""}
              {t("History")}
            </p>
          </div>
          <button
            onClick={onClose}
            type="button"
            className="-mt-1 -mr-1 inline-flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full bg-white/[0.06] text-muted-foreground outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
            aria-label={t("Sluiten")}
          >
            <X className="size-5" />
          </button>
        </header>

        <div className="min-h-0 overflow-y-auto overscroll-contain px-5 pb-[calc(1.25rem+env(safe-area-inset-bottom))]">
          {loadError ? (
            <InlineAlert>{loadError}</InlineAlert>
          ) : !data ? (
            <div className="flex justify-center py-16" role="status" aria-label={t("Loading...")}>
              <div className="size-6 animate-spin rounded-full border-2 border-brand border-t-transparent motion-reduce:animate-none" />
            </div>
          ) : data.sessions.length === 0 ? (
            <p className="py-16 text-center text-sm text-muted-foreground">{t("No data yet for this exercise.")}</p>
          ) : (
            <History sessions={data.sessions} />
          )}
        </div>
      </div>
    </ModalOverlay>
  );
}

function History({ sessions }: { sessions: ExerciseProgressSession[] }) {
  const [showAll, setShowAll] = useState(false);
  const mode = statModeFor(sessions.flatMap((s) => s.sets));
  const newestFirst = [...sessions].reverse();
  const [last, ...earlier] = newestFirst;
  const record = bestSet(sessions, mode);
  const values = sessions.map((s) => topValue(s, mode));
  const showTrend = sessions.length > 1 && values.some((v) => v > 0);
  const visibleEarlier = showAll ? earlier : earlier.slice(0, EARLIER_LIMIT);
  const lastVolume = sessionVolume(last);
  const showEarlierVolume = visibleEarlier.some((s) => sessionVolume(s) > 0);
  const trendLabel = mode === "weight" ? t("Top set") : mode === "reps" ? t("Max reps") : t("Max duration");

  return (
    <div className="flex flex-col divide-y divide-white/[0.08]">
      <section aria-labelledby="history-last" className="pb-4">
        <div className="flex items-baseline justify-between gap-3">
          <h3 id="history-last" className="text-sm font-semibold text-brand">
            {t("Last time")}
          </h3>
          <p className="text-xs text-muted-foreground">
            {formatDate(last.startedAt, { weekday: "short", day: "numeric", month: "short" })} ·{" "}
            {daysAgo(last.startedAt)}
          </p>
        </div>
        <ol className="mt-2 flex flex-col gap-1">
          {doneSets(last).map((set, i) => (
            <li key={set.setNumber} className="flex items-center gap-3 rounded-xl bg-white/[0.05] px-3 py-2.5">
              <span className="w-5 text-sm tabular-nums text-muted-foreground">{i + 1}</span>
              <span className="flex-1 text-lg font-medium tabular-nums text-foreground">
                {formatSet(set, t("reps"))}
              </span>
              {set.rpe ? <span className="text-xs tabular-nums text-muted-foreground">RPE {set.rpe}</span> : null}
            </li>
          ))}
        </ol>
        {lastVolume > 0 && (
          <p className="mt-3 flex items-baseline justify-between gap-3 px-3 text-sm text-muted-foreground">
            {t("Total volume")}
            <span className="text-lg font-medium tabular-nums text-foreground">{formatVolumeNl(lastVolume)} kg</span>
          </p>
        )}
      </section>

      {record && (
        <section className="flex items-center justify-between gap-3 py-4">
          <div>
            <h3 className="text-sm font-semibold text-foreground">{t("Personal record")}</h3>
            <p className="text-xs text-muted-foreground">
              {formatDate(record.startedAt, { day: "numeric", month: "short", year: "numeric" })}
            </p>
          </div>
          <p className="text-right text-2xl font-medium tabular-nums text-foreground">
            {formatSet(record.set, t("reps"))}
          </p>
        </section>
      )}

      {showTrend && (
        <section className="py-4">
          <div className="flex items-baseline justify-between gap-3">
            <h3 className="text-sm font-semibold text-foreground">{trendLabel}</h3>
            <p className="text-xs tabular-nums text-muted-foreground">
              {formatTop(values[0], mode)} → {formatTop(values.at(-1)!, mode)}
            </p>
          </div>
          <ProgressChart
            values={values}
            positions={timePositions(sessions.map((s) => s.startedAt))}
            label={trendLabel}
            dates={sessions.map((s) => formatDate(s.startedAt, { day: "numeric", month: "short", year: "numeric" }))}
            formattedValues={values.map((value) => formatTop(value, mode))}
          />
          <div className="flex justify-between text-[11px] tabular-nums text-muted-foreground">
            <span>{formatDate(sessions[0].startedAt, { day: "numeric", month: "short", year: "2-digit" })}</span>
            <span>{formatDate(last.startedAt, { day: "numeric", month: "short", year: "2-digit" })}</span>
          </div>
        </section>
      )}

      {earlier.length > 0 && (
        <section aria-labelledby="history-earlier" className="pt-4">
          <div className="flex items-baseline justify-between gap-3">
            <h3 id="history-earlier" className="text-sm font-semibold text-foreground">
              {t("Earlier workouts")}
            </h3>
            {showEarlierVolume && <p className="text-xs text-muted-foreground">{t("Total volume")}</p>}
          </div>
          <ul className="mt-1 flex flex-col">
            {visibleEarlier.map((session) => (
              <li key={session.sessionId} className="flex gap-3 py-2">
                <span className="w-20 shrink-0 text-xs leading-5 text-muted-foreground">
                  {formatDate(session.startedAt, { day: "numeric", month: "short", year: "2-digit" })}
                </span>
                <span className="flex min-w-0 flex-1 flex-wrap gap-x-4 text-sm tabular-nums text-foreground">
                  {doneSets(session).map((set) => (
                    <span key={set.setNumber} className="whitespace-nowrap">
                      {formatSet(set, t("reps"))}
                    </span>
                  ))}
                </span>
                {sessionVolume(session) > 0 && (
                  <span className="shrink-0 whitespace-nowrap text-sm font-medium tabular-nums text-foreground">
                    <span className="sr-only">{t("Total volume")}: </span>
                    {formatVolumeNl(sessionVolume(session))} kg
                  </span>
                )}
              </li>
            ))}
          </ul>
          {earlier.length > EARLIER_LIMIT && (
            <button
              type="button"
              onClick={() => setShowAll((v) => !v)}
              className="min-h-11 w-full cursor-pointer rounded-full text-sm font-medium text-brand outline-none hover:text-brand-hover focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              {showAll ? t("Show less") : t("All sessions ({count})", { count: String(sessions.length) })}
            </button>
          )}
        </section>
      )}
    </div>
  );
}
