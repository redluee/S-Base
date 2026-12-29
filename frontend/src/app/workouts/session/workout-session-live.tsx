"use client";

import React, { useState, useEffect, useCallback, useMemo, useRef } from "react";
import { useRouter } from "next/navigation";
import { api } from "@/lib/api";
import { t } from "@/lib/lang";
import { useHydrated } from "@/lib/use-hydrated";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { InlineAlert } from "@/components/ui/inline-alert";
import { FileText } from "lucide-react";
import { ExerciseHistoryModal } from "@/app/workouts/(main)/exercises/exercise-history-modal";
import { WorkoutCompletionSummary } from "@/app/workouts/session/workout-completion-summary";
import { SessionRecordsCard } from "@/app/workouts/session/session-records-card";
import { RepTimerModal } from "@/app/workouts/session/rep-timer-modal";
import { SessionConflictDialog } from "@/app/workouts/session/session-conflict-dialog";
import { parseSessionConflict, sessionPath, type ActiveSessionInfo } from "@/app/workouts/session/session-conflict";
import type { FullWorkoutSession } from "@backend/types/shared";
import { leavePage, rememberSession, restoreSession } from "@/app/workouts/session/session-memory";
import { calculateTotalVolume } from "@/app/workouts/session/workout-session-helpers";
import { areAllExercisesFinished } from "@/app/workouts/session/workout-exercise-card-utils";
import { WorkoutSessionHeader } from "@/app/workouts/session/workout-session-header";
import { WorkoutSessionExerciseList } from "@/app/workouts/session/workout-session-exercise-list";
import { WorkoutSessionDialogs } from "@/app/workouts/session/workout-session-dialogs";
import { useElapsedTime } from "@/app/workouts/session/use-elapsed-time";
import { usePreviousSets } from "@/app/workouts/session/use-previous-sets";
import { RestTimerBar } from "@/app/workouts/session/rest-timer-bar";
import { nextRestSetNumber, restExerciseAfterMove, restExerciseAfterRemoval } from "@/app/workouts/session/rest-timer-state";
import { useRestTimer, useSessionWakeLock } from "@/app/workouts/session/use-rest-timer";
import { useRepTimer } from "@/app/workouts/session/use-rep-timer";
import { useSessionSetActions } from "@/app/workouts/session/use-session-set-actions";
import { useSessionExerciseActions } from "@/app/workouts/session/use-session-exercise-actions";
import { useSessionFinish } from "@/app/workouts/session/use-session-finish";
import { useSessionSync } from "@/app/workouts/session/use-session-sync";

function isExercisePerSide(ex: FullWorkoutSession["exercises"][number] | undefined): boolean {
  if (!ex) return false;
  return ex.perSide != null ? Boolean(ex.perSide) : Boolean(ex.templateExercise?.perSide);
}

interface WorkoutSessionProps {
  session?: FullWorkoutSession;
  autoFinish?: boolean;
}

export function WorkoutSessionLive({ session, autoFinish }: WorkoutSessionProps) {
  const hydrated = useHydrated();
  const [opened] = useState(session);
  const restored = useMemo(() => (hydrated && opened ? restoreSession(opened) : opened), [hydrated, opened]);
  // A refresh brings newer props, and the back button can return with any of them
  useEffect(() => () => void (session && leavePage(session)), [session]);
  return <LiveSession key={restored === opened ? "page" : "device"} session={restored} autoFinish={autoFinish} />;
}

function LiveSession({ session: initialSession, autoFinish = false }: WorkoutSessionProps) {
  const router = useRouter();
  const [session, setSession] = useState<FullWorkoutSession | null>(initialSession ?? null);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [createError, setCreateError] = useState<string | null>(null);
  const nameCancelRef = useRef(false);

  const [isSummaryView, setIsSummaryView] = useState(false);
  const isPaused = Boolean(session?.pausedAt) && !session?.completedAt;
  const sessionRef = useRef(session);
  useEffect(() => {
    sessionRef.current = session;
    if (session) rememberSession(session);
  }, [session]);

  const loadedSessionId = session?.sessionId;
  const [elapsed, setElapsed] = useElapsedTime(session, sessionRef, isPaused, isSummaryView);
  const [previousSetsMap, setPreviousSetsMap] = usePreviousSets(session);
  const restTimer = useRestTimer(session?.exercises);
  const { restActive, restSecondsLeft, restTotalSeconds, activeRestExerciseIdx, activeRestSetIdx, soundEnabled, toggleSound } = restTimer;
  useSessionWakeLock(Boolean(session?.sessionId && !isPaused && !isSummaryView && !session?.completedAt), restActive);

  const [sessionName, setSessionName] = useState("");
  const [isEditingName, setIsEditingName] = useState(false);
  const [activeMenuExerciseId, setActiveMenuExerciseId] = useState<number | null>(null);
  const [activeEquipmentMenuExerciseId, setActiveEquipmentMenuExerciseId] = useState<number | null>(null);

  const [historyExerciseName, setHistoryExerciseName] = useState<string | null>(null);
  const [historyExerciseEquipment, setHistoryExerciseEquipment] = useState<string | null>(null);

  const handleSetHistoryExercise = (name: string | null, equipment?: string | null) => {
    setHistoryExerciseName(name);
    setHistoryExerciseEquipment(equipment || null);
  };

  const [showLeaveWarning, setShowLeaveWarning] = useState(false);

  const [startConflict, setStartConflict] = useState<ActiveSessionInfo | null>(null);
  const creatingRef = useRef(false);

  const createSession = useCallback(async (force = false) => {
    if (creatingRef.current) return;
    creatingRef.current = true;
    setLoading(true);
    setCreateError(null);
    try {
      const s = await api.workouts.sessions.create(undefined, force);
      setSession(s);
      router.replace(`/workouts/session/${s.sessionId}`);
    } catch (err) {
      const active = parseSessionConflict(err);
      if (active) {
        setStartConflict(active);
      } else {
        console.error("Failed to create session", err);
        setCreateError(t("Failed to start workout. Please try again."));
      }
    } finally {
      creatingRef.current = false;
      setLoading(false);
    }
  }, [router]);

  useEffect(() => {
    if (!session && !createError) {
      // eslint-disable-next-line react-hooks/set-state-in-effect
      createSession();
    }
  }, [session, createSession, createError]);

  const { unsynced, refreshUnsynced, saveExercises, togglePause, saveWorkoutTitle, syncVersionRef, syncPromiseChain, bypassWarningRef } =
    useSessionSync({ session, setSession, sessionRef, setSaving, setElapsed, sessionName, setIsEditingName, isSummaryView });

  const finish = useSessionFinish({
    session,
    setSession,
    sessionRef,
    loadedSessionId,
    sessionName,
    previousSetsMap,
    elapsed,
    setElapsed,
    isSummaryView,
    setIsSummaryView,
    setSaving,
    setActionError,
    refreshUnsynced,
    syncVersionRef,
    syncPromiseChain,
    bypassWarningRef,
    autoFinish,
  });
  const { summaryNotes, setSummaryNotes } = finish;

  // A newer version from the server replaces the name and notes, but not text that is being typed
  const savedName = session?.name || t("Workout Session");
  const savedNotes = session?.notes || "";
  const filled = useRef<{ name: string; notes: string } | null>(null);
  useEffect(() => {
    if (!loadedSessionId) return;
    const before = filled.current;
    filled.current = { name: savedName, notes: savedNotes };
    setSessionName((typed) => (!before || typed === before.name ? savedName : typed));
    setSummaryNotes((typed) => (!before || typed === before.notes ? savedNotes : typed));
  }, [loadedSessionId, savedName, savedNotes, setSummaryNotes]);

  const setActions = useSessionSetActions({
    session,
    setSession,
    saveExercises,
    previousSetsMap,
    activeRestExerciseIdx,
    activeRestSetIdx,
    startRestTimer: restTimer.startRestTimer,
    stopRestTimer: restTimer.stopRestTimer,
    moveRestTimer: restTimer.moveRestTimer,
  });

  const exerciseActions = useSessionExerciseActions({ session, sessionRef, setSession, saveExercises, setPreviousSetsMap });

  const { activeRepTimer, closeRepTimer, handleStartRepTimer, handleFinishRepTimer } = useRepTimer({
    session,
    sessionRef,
    loadedSessionId,
    completeSet: setActions.updateSetAndComplete,
  });

  function syncRestExercise(nextIdx: number | null) {
    if (activeRestExerciseIdx === null || nextIdx === activeRestExerciseIdx) return;
    if (nextIdx === null) restTimer.stopRestTimer();
    else restTimer.moveRestToExercise(nextIdx);
  }

  function handleRemoveExercise(id: number) {
    const idx = (session?.exercises ?? []).findIndex((ex) => ex.sessionExerciseId === id);
    if (idx >= 0) syncRestExercise(restExerciseAfterRemoval(activeRestExerciseIdx, idx));
    exerciseActions.removeExercise(id);
  }

  function handleMoveExercise(from: number, to: number) {
    if (to < 0 || to >= (session?.exercises?.length ?? 0)) return;
    syncRestExercise(restExerciseAfterMove(activeRestExerciseIdx, from, to));
    if (to < from) exerciseActions.moveExerciseUpDirect(from);
    else exerciseActions.moveExerciseDownDirect(from);
  }

  function handleBackClick(e: React.MouseEvent) {
    e.preventDefault();
    if (session?.completedAt) {
      bypassWarningRef.current = true;
      router.push(`/workouts/history/${session.sessionId}`);
    } else if (unsynced) {
      setShowLeaveWarning(true);
    } else {
      bypassWarningRef.current = true;
      router.push("/workouts");
    }
  }

  function confirmLeave() {
    bypassWarningRef.current = true;
    router.push("/workouts");
  }


  const exercises = session?.exercises ?? [];

  if (!session && startConflict) {
    return (
      <SessionConflictDialog
        key={startConflict.sessionId}
        session={startConflict}
        busy={loading}
        onResume={(options) => router.replace(sessionPath(startConflict.sessionId, options?.finish))}
        onStartNew={async () => {
          setStartConflict(null);
          await createSession();
        }}
        onCancel={() => router.push("/workouts")}
      />
    );
  }

  if (!session && createError) {
    return (
      <div className="py-20 flex flex-col items-center justify-center gap-4 text-center">
        <InlineAlert>{createError}</InlineAlert>
        <div className="flex flex-col sm:flex-row gap-2 w-full sm:w-auto">
          <Button onClick={() => createSession()} className="min-h-11 bg-brand text-zinc-950 hover:bg-brand-hover font-semibold">
            {t("Retry")}
          </Button>
          <Button variant="outline" onClick={() => router.push("/workouts")} className="min-h-11">
            {t("Back to workouts")}
          </Button>
        </div>
      </div>
    );
  }

  if (loading || !session) {
    return (
      <div className="py-20 flex flex-col items-center justify-center gap-3">
        <div className="animate-spin size-8 border-4 border-brand border-t-transparent rounded-full" />
        <span className="text-sm text-muted-foreground">{t("Starting workout session...")}</span>
      </div>
    );
  }

  if (isSummaryView) {
    return (
      <>
        <WorkoutCompletionSummary
          error={actionError}
          sessionName={sessionName}
          setSessionName={setSessionName}
          summaryNotes={summaryNotes}
          setSummaryNotes={setSummaryNotes}
          summaryHours={finish.summaryHours}
          setSummaryHours={finish.setSummaryHours}
          summaryMinutes={finish.summaryMinutes}
          setSummaryMinutes={finish.setSummaryMinutes}
          summarySeconds={finish.summarySeconds}
          setSummarySeconds={finish.setSummarySeconds}
          totalVolume={calculateTotalVolume(session)}
          personalRecords={finish.personalRecords}
          saving={saving}
          onSave={finish.saveWorkoutSummary}
          onCancel={() => setIsSummaryView(false)}
          onDiscard={() => finish.setShowDiscardConfirm(true)}
          savedLocally={finish.savedLocally}
          onLeave={() => {
            bypassWarningRef.current = true;
            router.push("/workouts");
          }}
        />
        <ConfirmDialog
          open={finish.showDiscardConfirm}
          title={t("Discard Workout")}
          description={t("Are you sure you want to delete this active workout session? This cannot be undone.")}
          cancelLabel={t("Cancel")}
          confirmLabel={t("Delete")}
          onCancel={() => finish.setShowDiscardConfirm(false)}
          onConfirm={finish.discardWorkout}
          tone="destructive"
          busy={finish.discarding}
        />
      </>
    );
  }

  return (
    <div className="flex flex-col min-h-[calc(100vh-8rem)]">
      <WorkoutSessionHeader
        session={session}
        sessionName={sessionName}
        setSessionName={setSessionName}
        isEditingName={isEditingName}
        setIsEditingName={setIsEditingName}
        nameCancelRef={nameCancelRef}
        saveWorkoutTitle={saveWorkoutTitle}
        handleBackClick={handleBackClick}
        elapsed={elapsed}
        isPaused={isPaused}
        togglePause={togglePause}
        updateElapsedSeconds={finish.updateElapsedSeconds}
        saving={saving}
        handleSaveHistoryEdit={finish.handleSaveHistoryEdit}
        handleFinishClick={finish.handleFinishClick}
        allExercisesFinished={areAllExercisesFinished(exercises)}
        unsynced={unsynced}
        actionError={actionError}
        setProgress={{
          done: exercises.reduce((n, ex) => n + (ex.sets ?? []).filter((s) => s.completed === 1).length, 0),
          total: exercises.reduce((n, ex) => n + (ex.sets ?? []).length, 0),
        }}
      />

      {/* Workout Notes Card - Only in edit mode of a completed session */}
      {session?.completedAt ? (
        <div className="bg-card ring-1 ring-white/[0.06] rounded-[1.75rem] p-4 mb-6">
          <div className="flex items-center gap-1.5 text-xs font-semibold text-muted-foreground uppercase tracking-wider mb-2">
            <FileText className="size-3.5 text-brand" />
            <span>{t("Notes")}</span>
          </div>
          <Textarea aria-label={t("Write session feedback, how you felt, details...")}
            value={summaryNotes}
            onChange={(e) => setSummaryNotes(e.target.value)}
            placeholder={t("Write session feedback, how you felt, details...")}
            className="bg-white/5 border-border min-h-[60px] text-xs text-foreground focus-visible:ring-brand"
          />
        </div>
      ) : null}

      {session?.completedAt && session.sessionId ? <SessionRecordsCard sessionId={session.sessionId} /> : null}

      <WorkoutSessionExerciseList
        exercises={exercises}
        cardProps={{
          saving,
          replacingExerciseId: exerciseActions.replacingExerciseId,
          setReplacingExerciseId: exerciseActions.setReplacingExerciseId,
          replaceName: exerciseActions.replaceName,
          setReplaceName: exerciseActions.setReplaceName,
          replaceExercise: exerciseActions.replaceExercise,
          onStartEditing: exerciseActions.startEditingExercise,
          updateExercise: exerciseActions.updateExercise,
          removeExercise: handleRemoveExercise,
          moveExerciseUpDirect: (idx) => handleMoveExercise(idx, idx - 1),
          moveExerciseDownDirect: (idx) => handleMoveExercise(idx, idx + 1),
          updateSet: setActions.updateSet,
          addSet: setActions.addSet,
          toggleSetCompleted: setActions.toggleSetCompleted,
          removeSet: setActions.removeSet,
          previousSetsMap,
          lastCompletedSet: setActions.lastCompletedSet,
          activeMenuExerciseId,
          setActiveMenuExerciseId,
          activeEquipmentMenuExerciseId,
          setActiveEquipmentMenuExerciseId,
          setHistoryExerciseName: handleSetHistoryExercise,
          onStartRepTimer: handleStartRepTimer,
          highlightZeroReps: finish.highlightZeroReps,
        }}
        addControls={{
          showAddExercise: exerciseActions.showAddExercise,
          setShowAddExercise: exerciseActions.setShowAddExercise,
          newExerciseName: exerciseActions.newExerciseName,
          setNewExerciseName: exerciseActions.setNewExerciseName,
          addExercise: exerciseActions.addExercise,
          setUnknownExerciseDraft: exerciseActions.setUnknownExerciseDraft,
        }}
        unknownExerciseDraft={exerciseActions.unknownExerciseDraft}
        setUnknownExerciseDraft={exerciseActions.setUnknownExerciseDraft}
        addExerciseFromDraft={exerciseActions.addExerciseFromDraft}
        editingExerciseIdx={exerciseActions.editingExerciseIdx}
        editingExerciseDraft={exerciseActions.editingExerciseDraft}
        stopEditing={exerciseActions.stopEditing}
        setEditingExerciseDraft={exerciseActions.setEditingExerciseDraft}
        saveEditedExercise={exerciseActions.saveEditedExercise}
        onFinish={session.completedAt ? undefined : finish.handleFinishClick}
      />

      <RestTimerBar
        active={restActive}
        ended={!restActive && activeRestExerciseIdx !== null && restTotalSeconds > 0}
        secondsLeft={restSecondsLeft}
        totalSeconds={restTotalSeconds}
        nextSetNumber={nextRestSetNumber(exercises[activeRestExerciseIdx ?? -1], activeRestSetIdx)}
        onAdjust={restTimer.adjustRestTimer}
        onSkip={restTimer.stopRestTimer}
        soundEnabled={soundEnabled}
        onToggleSound={toggleSound}
      />

      <WorkoutSessionDialogs
        showLeaveWarning={showLeaveWarning}
        setShowLeaveWarning={setShowLeaveWarning}
        confirmLeave={confirmLeave}
        showFinishedWarning={finish.showFinishedWarning}
        setShowFinishedWarning={finish.setShowFinishedWarning}
        proceedToSummary={finish.proceedToSummary}
        showZeroRepsWarning={finish.showZeroRepsWarning}
        setShowZeroRepsWarning={finish.setShowZeroRepsWarning}
        handleZeroRepsConfirm={finish.handleZeroRepsConfirm}
      />

      {historyExerciseName && (
        <ExerciseHistoryModal
          exerciseName={historyExerciseName}
          equipment={historyExerciseEquipment ?? undefined}
          onClose={() => handleSetHistoryExercise(null, null)}
        />
      )}

      {activeRepTimer && (
        <RepTimerModal
          key={`${activeRepTimer.exIdx}-${activeRepTimer.setIdx}`}
          sessionId={session.sessionId}
          exIdx={activeRepTimer.exIdx}
          setIdx={activeRepTimer.setIdx}
          restored={activeRepTimer.restored ?? null}
          exerciseName={activeRepTimer.exerciseName}
          setNumber={activeRepTimer.setNumber}
          targetDurationSeconds={activeRepTimer.targetDurationSeconds}
          perSide={isExercisePerSide(session.exercises?.[activeRepTimer.exIdx])}
          onFinish={handleFinishRepTimer}
          onClose={closeRepTimer}
        />
      )}
    </div>
  );
}
