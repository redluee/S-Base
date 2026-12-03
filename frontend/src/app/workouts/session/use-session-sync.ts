import { useCallback, useEffect, useRef, useState, type Dispatch, type MutableRefObject, type SetStateAction } from "react";
import { t } from "@/lib/lang";
import { cancelScheduledSound, clearActiveNotifications } from "@/app/workouts/session/sound";
import { pauseSession, resumeSession, sessionElapsedSeconds } from "@/app/workouts/workout-time";
import {
  getOfflineSession,
  saveOfflineSession,
  clearOfflineSession,
  syncOfflineSession,
  recordSyncFailure,
  sendSessionExercises,
} from "@/app/workouts/session/offline-workout";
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

  useEffect(() => {
    if (session?.sessionId) {
      const offlineData = getOfflineSession(session.sessionId);
      if (offlineData?.pendingSync && navigator.onLine) {
        syncOfflineSession(session.sessionId).then((synced) => {
          if (synced) setSession(synced);
        });
      }
    }
  }, [session?.sessionId, setSession]);

  const refreshUnsynced = useCallback(() => {
    const id = sessionRef.current?.sessionId;
    setUnsynced(Boolean(id && getOfflineSession(id)?.pendingSync));
  }, [sessionRef]);

  async function saveExercises(exercises: SessionExercise[]) {
    if (!session) return;
    setSaving(true);
    const currentVersion = ++syncVersionRef.current;

    const updatedSession: FullWorkoutSession = {
      ...session,
      exercises,
    };
    saveOfflineSession(updatedSession, false);
    const savedRevision = getOfflineSession(session.sessionId)?.revision;

    syncPromiseChain.current = syncPromiseChain.current.then(async () => {
      try {
        const s = await sendSessionExercises(session.sessionId, exercises);

        if (currentVersion === syncVersionRef.current) setSession(s);
        if (getOfflineSession(session.sessionId)?.revision === savedRevision) clearOfflineSession(session.sessionId);
        refreshUnsynced();
      } catch (err) {
        console.warn("Failed to sync exercises to server (saved offline)", err);
        const outcome = recordSyncFailure(session.sessionId, err);
        if (outcome === "dropped" && currentVersion === syncVersionRef.current) {
          const local = getOfflineSession(session.sessionId);
          if (local) setSession({ ...session, exercises: local.session.exercises });
        }
        refreshUnsynced();
      } finally {
        if (currentVersion === syncVersionRef.current) {
          setSaving(false);
        }
      }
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
