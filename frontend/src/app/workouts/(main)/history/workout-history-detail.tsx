"use client";

import { APP_TIME_ZONE, parseDateString } from "@backend/shared/dates";
import { exerciseKey } from "@backend/shared/workout";
import type { FullWorkoutSession, PersonalRecord } from "@backend/types/shared";
import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { HistoryActions } from "@/app/workouts/(main)/history/history-actions";
import { HistoryExerciseCard, HistoryRecords } from "@/app/workouts/(main)/history/history-exercise-card";
import { useCelebration } from "@/app/workouts/(main)/history/use-celebration";
import { formatVolumeNl } from "@/app/workouts/number-input";
import { getOfflineSession, syncOfflineSession } from "@/app/workouts/session/offline-workout";
import { SESSION_TYPES } from "@/app/workouts/session/personal-records";
import { calculateTotalVolume } from "@/app/workouts/session/workout-session-helpers";
import { sessionIcon } from "@/app/workouts/templates/template-meta";
import { WorkoutIcon } from "@/app/workouts/templates/workout-icon";
import { formatSessionDuration, sessionElapsedSeconds } from "@/app/workouts/workout-time";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { PageAlert } from "@/components/ui/inline-alert";
import { api } from "@/lib/api";
import { t } from "@/lib/lang";

function whenLabel(session: FullWorkoutSession): string {
  const started = parseDateString(session.startedAt);
  const time = (date: Date) =>
    date.toLocaleTimeString("nl-NL", { hour: "2-digit", minute: "2-digit", timeZone: APP_TIME_ZONE });
  const day = started.toLocaleDateString("nl-NL", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
    timeZone: APP_TIME_ZONE,
  });
  const until = session.completedAt ? `–${time(parseDateString(session.completedAt))}` : "";
  return `${day}, ${time(started)}${until}`;
}

function Stat({ label, value, unit }: { label: string; value: string; unit?: string }) {
  return (
    <div className="flex min-w-0 flex-col-reverse justify-end">
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="text-xl font-medium whitespace-nowrap text-foreground tabular-nums sm:text-3xl">
        {value}
        {unit && <span className="ml-1 text-xs font-normal text-muted-foreground sm:text-sm">{unit}</span>}
      </dd>
    </div>
  );
}

export function WorkoutHistoryDetail({ session: initialSession, records }: {
  session: FullWorkoutSession;
  records: PersonalRecord[];
}) {
  const router = useRouter();
  const [actionError, setActionError] = useState<string | null>(null);
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [session, setSession] = useState<FullWorkoutSession>(
    () => getOfflineSession(initialSession.sessionId)?.session ?? initialSession,
  );
  useCelebration();

  useEffect(() => {
    const { sessionId } = initialSession;
    if (!getOfflineSession(sessionId)?.pendingSync || !navigator.onLine) return;
    void syncOfflineSession(sessionId).then((synced) => {
      if (synced) setSession(synced);
    });
  }, [initialSession]);

  async function handleDelete() {
    if (deleting) return;
    setDeleting(true);
    setActionError(null);
    try {
      await api.workouts.sessions.delete(session.sessionId);
      setShowDeleteConfirm(false);
      router.push("/workouts/history");
      router.refresh();
    } catch (err) {
      console.error("Failed to delete workout", err);
      setShowDeleteConfirm(false);
      setActionError(t("Workout deletion failed. Try again."));
    } finally {
      setDeleting(false);
    }
  }

  const exercises = session.exercises ?? [];
  const sets = exercises.flatMap((exercise) => exercise.sets ?? []);
  const setsDone = sets.filter((set) => set.completed === 1).length;
  const volume = calculateTotalVolume(session);
  const sessionRecords = records.filter((record) => SESSION_TYPES.has(record.type));
  const recordsOf = (name: string) =>
    records.filter((record) => !SESSION_TYPES.has(record.type) && exerciseKey(record.exerciseName ?? "") === exerciseKey(name));

  return (
    <div>
      <div className="mb-4 flex items-center justify-between gap-3">
        <Link
          href="/workouts/history"
          className="group inline-flex min-h-11 items-center gap-1.5 rounded-lg text-sm text-muted-foreground transition-colors outline-none hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50"
        >
          <ArrowLeft className="size-4 transition-transform duration-150 ease-out group-hover:-translate-x-0.5" aria-hidden="true" />
          {t("History")}
        </Link>
        <HistoryActions session={session} onDelete={() => setShowDeleteConfirm(true)} />
      </div>

      <header className="flex items-center gap-4">
        <WorkoutIcon icon={sessionIcon(session)} className="size-14" />
        <div className="min-w-0">
          <h1 className="font-display text-2xl text-balance wrap-anywhere text-foreground sm:text-3xl">
            {session.name?.trim() || t("Workout Session")}
          </h1>
          <p className="mt-1 text-sm text-muted-foreground tabular-nums first-letter:uppercase">{whenLabel(session)}</p>
        </div>
      </header>

      <PageAlert className="mt-4">{actionError}</PageAlert>

      <dl className="mt-6 grid grid-cols-3 gap-4 border-y border-border py-4">
        <Stat label={t("Total volume")} value={formatVolumeNl(volume)} unit="kg" />
        <Stat
          label={t("Duration")}
          value={session.completedAt ? formatSessionDuration(sessionElapsedSeconds(session, 0)) : t("in progress")}
        />
        <Stat label={t("Sets")} value={setsDone === sets.length ? String(setsDone) : `${setsDone}/${sets.length}`} />
      </dl>

      {sessionRecords.length > 0 && <HistoryRecords records={sessionRecords} className="mt-4" />}

      {session.notes && (
        <section className="mt-6">
          <h2 className="text-sm font-medium text-foreground">{t("Notes")}</h2>
          <p className="mt-1 max-w-[70ch] text-sm leading-relaxed wrap-anywhere whitespace-pre-wrap text-muted-foreground">
            {session.notes}
          </p>
        </section>
      )}

      <ul className="mt-6 flex flex-col gap-3">
        {exercises.map((exercise, index) => (
          <HistoryExerciseCard
            key={exercise.sessionExerciseId ?? index}
            exercise={exercise}
            records={recordsOf(exercise.exerciseName)}
          />
        ))}
      </ul>

      <ConfirmDialog
        open={showDeleteConfirm}
        title={t("Delete this workout?")}
        description={t("This workout and all its sets will be permanently removed from your history.")}
        cancelLabel={t("Cancel")}
        confirmLabel={t("Delete")}
        tone="destructive"
        busy={deleting}
        onCancel={() => setShowDeleteConfirm(false)}
        onConfirm={handleDelete}
      />
    </div>
  );
}
