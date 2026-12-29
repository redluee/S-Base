import { useCallback, useEffect, useRef, useState, type Dispatch, type MutableRefObject, type SetStateAction } from "react";
import { api } from "@/lib/api";
import { t } from "@/lib/lang";
import { cancelScheduledSound, clearActiveNotifications } from "@/app/workouts/session/sound";
import { pauseSession, resumeSession, sessionElapsedSeconds } from "@/app/workouts/workout-time";
import {
  getOfflineSession,
  saveOfflineSession,
  syncOfflineSession,
  OFFLINE_SYNC_EVENT,
} from "@/app/workouts/session/offline-workout";
import { stageExerciseEdit } from "@/app/workouts/session/session-edit-sync";
import type { FullWorkoutSession, SessionExercise } from "@backend/types/shared";

interface SessionSyncArgs {
  session: FullWorkoutSession | null;
  setSession: Dispatch<SetStateAction<FullWorkoutSession | null>>;
  sessionRef: MutableRefObject<FullWorkoutSession | null>;
  setSaving: Dispatch<SetStateAction<boolean>>;
  setElapsed: Dispatch<SetStateAction<number>>;
  sessionName: string;
  setIsEditingName: (editing: boolean) => void;
  isSummaryView: boolean;
}

export function useSessionSync({
  session,
  setSession,
  sessionRef,
  setSaving,
  setElapsed,
  sessionName,
  setIsEditingName,
  isSummaryView,
}: SessionSyncArgs) {
  const [unsynced, setUnsynced] = useState(false);
  const bypassWarningRef = useRef(false);

  // Synchronization queue and version tracking to avoid concurrent API race conditions
  const syncVersionRef = useRef(0);
  const syncPromiseChain = useRef<Promise<unknown>>(Promise.resolve());

  const refreshUnsynced = useCallback(() => {
    const id = sessionRef.current?.sessionId;
    setUnsynced(Boolean(id && getOfflineSession(id)?.pendingSync));
  }, [sessionRef]);

  useEffect(() => {
    window.addEventListener(OFFLINE_SYNC_EVENT, refreshUnsynced);
    return () => window.removeEventListener(OFFLINE_SYNC_EVENT, refreshUnsynced);
  }, [refreshUnsynced]);

  // Every save replaces the exercise list on the server, so this page has to work from the
  // newest version: send what is still waiting, or else fetch what another tab or phone saved.
  // The answer is dropped when the user changed something in the meantime.
  const loadedSessionId = session?.sessionId;
  useEffect(() => {
    if (!loadedSessionId) return;
    const catchUp = async () => {
      if (!navigator.onLine) return;
      const version = syncVersionRef.current;
      const pending = Boolean(getOfflineSession(loadedSessionId)?.pendingSync);
      try {
        const latest = pending
          ? await syncOfflineSession(loadedSessionId)
          : await api.workouts.sessions.get(loadedSessionId);
        if (!latest || version !== syncVersionRef.current) return;
        if (getOfflineSession(loadedSessionId)?.pendingSync) return;
        setSession(latest);
      } catch (err) {
        console.warn("Failed to load the latest session", err);
      }
    };
    const onVisible = () => {
      if (document.visibilityState === "visible") void catchUp();
    };
    void catchUp();
    document.addEventListener("visibilitychange", onVisible);
    window.addEventListener("focus", onVisible);
    return () => {
      document.removeEventListener("visibilitychange", onVisible);
      window.removeEventListener("focus", onVisible);
    };
  }, [loadedSessionId, setSession]);

  async function saveExercises(exercises: SessionExercise[]) {
    if (!session) return;
    setSaving(true);
    const currentVersion = ++syncVersionRef.current;
    const send = stageExerciseEdit({ ...session, exercises });

    syncPromiseChain.current = syncPromiseChain.current.then(async () => {
      const saved = await send();
      const isLatest = currentVersion === syncVersionRef.current;
      if (saved && isLatest) setSession(saved);
      refreshUnsynced();
      if (isLatest) setSaving(false);
    });

    await syncPromiseChain.current;
  }

  useEffect(() => {
    return () => {
      cancelScheduledSound();
      clearActiveNotifications();
    };
  }, []);

  // Warn on window leave only while changes exist that the server has not received yet
  useEffect(() => {
    const handleBeforeUnload = (e: BeforeUnloadEvent) => {
      cancelScheduledSound();
      clearActiveNotifications();
      if (bypassWarningRef.current || !session || isSummaryView || session.completedAt) return;
      if (!getOfflineSession(session.sessionId)?.pendingSync) return;
      e.preventDefault();
      e.returnValue = t("Unsynced changes sync warning");
      return e.returnValue;
    };

    window.addEventListener("beforeunload", handleBeforeUnload);
    return () => {
      cancelScheduledSound();
      clearActiveNotifications();
      window.removeEventListener("beforeunload", handleBeforeUnload);
    };
  }, [session, isSummaryView]);

  async function togglePause() {
    if (!session || session.completedAt) return;
    const now = Date.now();
    const next = session.pausedAt ? resumeSession(session, now) : pauseSession(session, now);
    setSession(next);
    setElapsed(sessionElapsedSeconds(next, now));
    saveOfflineSession(next, false);

    const currentVersion = ++syncVersionRef.current;
    syncPromiseChain.current = syncPromiseChain.current.then(async () => {
      const synced = await syncOfflineSession(next.sessionId);
      if (synced && currentVersion === syncVersionRef.current) setSession(synced);
      refreshUnsynced();
    });
    await syncPromiseChain.current;
  }

  async function saveWorkoutTitle() {
    if (!session || !sessionName.trim()) return;
    setIsEditingName(false);
    if (sessionName.trim() === session.name) return;
    const updatedSession: FullWorkoutSession = {
      ...session,
      name: sessionName.trim(),
    };
    setSession(updatedSession);
    saveOfflineSession(updatedSession, false);
    const currentVersion = ++syncVersionRef.current;
    syncPromiseChain.current = syncPromiseChain.current.then(async () => {
      const synced = await syncOfflineSession(updatedSession.sessionId);
      if (synced && currentVersion === syncVersionRef.current) setSession(synced);
      refreshUnsynced();
    });
    await syncPromiseChain.current;
  }

  return { unsynced, refreshUnsynced, saveExercises, togglePause, saveWorkoutTitle, syncVersionRef, syncPromiseChain, bypassWarningRef };
}
