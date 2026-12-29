"use client";

import React, { useState, useEffect } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { api } from "@/lib/api";
import { InlineAlert } from "@/components/ui/inline-alert";
import { sessionElapsedSeconds } from "@/app/workouts/workout-time";
import { clearOfflineSession } from "@/app/workouts/session/offline-workout";
import { clearSetTimerSnapshot } from "@/app/workouts/session/set-timer";
import { t } from "@/lib/lang";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import { WorkoutIcon } from "@/app/workouts/templates/workout-icon";
import { sessionIcon } from "@/app/workouts/templates/template-meta";
import { Play, CheckCircle2, Trash2, Timer } from "lucide-react";
import type { WorkoutSession } from "@backend/types/workout";
import { formatClock } from "@/app/workouts/duration";
import { parseDateString } from "@backend/shared/dates";


export function RunningWorkoutCard({
  session,
  onDiscard,
  compact = false,
}: {
  session: WorkoutSession;
  onDiscard?: () => void;
  compact?: boolean;
}) {
  const router = useRouter();
  const [elapsed, setElapsed] = useState<number>(0);
  const [isDeleting, setIsDeleting] = useState(false);
  const [showConfirmDelete, setShowConfirmDelete] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);
  const isPaused = Boolean(session.pausedAt);
  const sessionHref = `/workouts/session/${session.sessionId}`;
  const continueLabel = isPaused ? t("Hervatten") : t("Doorgaan");

  useEffect(() => {
    const updateElapsed = () => {
      setElapsed(sessionElapsedSeconds(session, Date.now()));
    };

    updateElapsed();
    if (isPaused) return;
    const interval = setInterval(updateElapsed, 1000);
    return () => clearInterval(interval);
  }, [session, isPaused]);

  const handleDelete = async (e: React.MouseEvent) => {
    e.preventDefault();
    e.stopPropagation();
    setIsDeleting(true);
    setDeleteError(null);
    try {
      await api.workouts.sessions.delete(session.sessionId);
      clearOfflineSession(session.sessionId);
      clearSetTimerSnapshot(session.sessionId);
      setShowConfirmDelete(false);
      if (onDiscard) {
        onDiscard();
      } else {
        router.refresh();
      }
    } catch (err) {
      console.error("Failed to delete session", err);
      setDeleteError(t("Workout verwijderen mislukt. Probeer het opnieuw."));
    } finally {
      setIsDeleting(false);
    }
  };

  const startTimeFormatted = React.useMemo(() => {
    const date = parseDateString(session.startedAt);
    return date.toLocaleTimeString("nl-NL", { hour: "2-digit", minute: "2-digit" });
  }, [session.startedAt]);

  if (compact) {
    return (
      <Link
        href={sessionHref}
        aria-label={`${continueLabel}: ${session.name || t("Workout Session")}`}
        className="group block rounded-[1.75rem] bg-card ring-1 ring-brand/40 p-3.5 sm:p-4 outline-none select-none [-webkit-tap-highlight-color:transparent] transition-[transform,background-color,box-shadow] duration-150 ease-out hover:bg-secondary hover:ring-brand/70 active:scale-[0.985] focus-visible:ring-2 focus-visible:ring-brand focus-visible:ring-offset-2 focus-visible:ring-offset-background motion-reduce:active:scale-100"
      >
        <div className="flex items-center justify-between gap-3">
          <div className="flex items-center gap-3 min-w-0">
            <WorkoutIcon icon={sessionIcon(session)} className="size-11 bg-brand/15" />

            <div className="min-w-0">
              <span className="text-[11px] font-semibold text-brand uppercase tracking-wider">
                {isPaused ? t("Workout gepauzeerd") : t("Lopende workout")}
              </span>
              <h3 className="font-semibold text-sm text-foreground truncate">
                {session.name || t("Workout Session")}
              </h3>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <div className="hidden sm:flex items-center gap-1 text-xs font-semibold text-brand tabular-nums">
              <Timer className="size-3.5" aria-hidden="true" />
              <span>{formatClock(elapsed)}</span>
            </div>
            <span
              aria-hidden="true"
              className="inline-flex items-center justify-center rounded-full bg-brand text-zinc-950 group-hover:bg-brand-hover font-semibold text-sm leading-none min-h-11 px-4 transition-colors"
            >
              <span>{continueLabel}</span>
              <Play className="size-3 ml-1 fill-zinc-950" />
            </span>
          </div>
        </div>
      </Link>
    );
  }

  return (
    <div className="rounded-[1.75rem] bg-card ring-1 ring-brand/40 p-5 sm:p-6">
      <div className="flex flex-col gap-4">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <span className="block text-xs font-semibold text-brand uppercase tracking-wider mb-1.5">
              {isPaused ? t("Workout gepauzeerd") : t("Workout in uitvoering")}
            </span>
            <h2 className="font-semibold text-xl sm:text-2xl text-foreground tracking-tight break-words">
              {session.name || t("Workout Session")}
            </h2>
          </div>

          <div
            role="timer"
            aria-label={t("Verstreken tijd")}
            className="flex items-center gap-1.5 bg-brand/10 text-brand font-bold text-sm sm:text-base px-3 py-1.5 rounded-full shrink-0 tabular-nums"
          >
            <Timer className="size-4" aria-hidden="true" />
            <span>{formatClock(elapsed)}</span>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2 text-xs">
          {session.exerciseCount !== undefined && (
            <span className="px-2.5 py-1 rounded-full bg-white/[0.06] text-foreground font-medium">
              {session.exerciseCount} {session.exerciseCount === 1 ? t("oefening") : t("oefeningen")}
            </span>
          )}
          {session.completedSetsCount !== undefined && session.totalSetsCount !== undefined && (
            <span className="px-2.5 py-1 rounded-full bg-white/[0.06] text-foreground font-medium">
              {session.completedSetsCount} / {session.totalSetsCount} {t("sets voltooid")}
            </span>
          )}
          <span className="px-2.5 py-1 rounded-full bg-white/[0.06] text-muted-foreground font-medium">
            {t("Gestart om")} {startTimeFormatted}
          </span>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 pt-3 border-t border-white/10">
          <div className="flex flex-col sm:flex-row items-stretch gap-2 w-full sm:w-auto">
            <ButtonLink
              href={sessionHref}
              className="rounded-full px-5 min-h-11 bg-brand text-zinc-950 hover:bg-brand-hover font-semibold text-sm"
            >
              <Play className="size-4 mr-1.5 fill-zinc-950" />
              {continueLabel}
            </ButtonLink>
            <ButtonLink
              href={`${sessionHref}?afronden=1`}
              variant="outline"
              className="rounded-full px-5 min-h-11 font-semibold text-sm"
            >
              <CheckCircle2 className="size-4 mr-1.5 text-brand" />
              {t("Workout afronden")}
            </ButtonLink>
          </div>

          {showConfirmDelete ? (
            <div className="flex flex-wrap items-center gap-2 text-xs w-full sm:w-auto sm:justify-end">
              <span className="text-muted-foreground font-medium">{t("Zeker weten?")}</span>
              <Button
                variant="destructive"
                disabled={isDeleting}
                onClick={handleDelete}
                className="rounded-full min-h-11 px-3 text-xs"
              >
                {isDeleting ? t("Wissen...") : t("Ja, wis workout")}
              </Button>
              <Button
                variant="ghost"
                onClick={() => {
                  setShowConfirmDelete(false);
                  setDeleteError(null);
                }}
                className="rounded-full min-h-11 px-3 text-xs text-muted-foreground hover:text-foreground"
              >
                {t("Annuleren")}
              </Button>
            </div>
          ) : (
            <button
              type="button"
              onClick={() => setShowConfirmDelete(true)}
              className="min-h-11 px-2 text-sm text-muted-foreground hover:text-destructive flex items-center gap-1.5 transition-colors font-medium outline-none focus-visible:ring-3 focus-visible:ring-ring/50 rounded-full"
            >
              <Trash2 className="size-4" aria-hidden="true" />
              <span>{t("Workout annuleren")}</span>
            </button>
          )}
        </div>
        <InlineAlert>{deleteError}</InlineAlert>
      </div>
    </div>
  );
}
