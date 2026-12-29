import { useState, type Dispatch, type MutableRefObject, type SetStateAction } from "react";
import { applyExerciseDraft, setsFromDraft } from "@/app/workouts/session/edit-exercise";
import { createTempExerciseId, setExerciseAssisted } from "@/app/workouts/session/offline-workout";
import { resolveTempExerciseId } from "@/app/workouts/session/offline-sync-coordination";
import type { ExerciseRowData } from "@/app/workouts/(main)/exercises/exercise-edit-block";
import {
  buildEditDraft,
  defaultSetList,
  draftFromSuggestion,
  fetchLastCompletedSets,
  parseDraftValues,
  scrollToSessionExercise,
  setsFromHistory,
  type HistorySetInput,
} from "@/app/workouts/session/workout-session-helpers";
import type { FullWorkoutSession, SessionExercise, SessionSet } from "@backend/types/shared";
import { DEFAULT_CATEGORY, DEFAULT_REST_SECONDS } from "@backend/shared/workout";
import { parseClock } from "@/app/workouts/duration";

interface ExerciseActionsArgs {
  session: FullWorkoutSession | null;
  sessionRef: MutableRefObject<FullWorkoutSession | null>;
  setSession: Dispatch<SetStateAction<FullWorkoutSession | null>>;
  saveExercises: (exercises: SessionExercise[]) => Promise<void>;
  setPreviousSetsMap: Dispatch<SetStateAction<Record<string, SessionSet[]>>>;
}

interface EditingExercise {
  id: number;
  mode: "edit" | "replace";
}

export interface ExerciseChanges {
  category?: string;
  equipment?: string;
  isAssisted?: boolean;
}

export function useSessionExerciseActions({ session, sessionRef, setSession, saveExercises, setPreviousSetsMap }: ExerciseActionsArgs) {
  const [newExerciseName, setNewExerciseName] = useState("");
  const [showAddExercise, setShowAddExercise] = useState(false);
  const [unknownExerciseDraft, setUnknownExerciseDraft] = useState<ExerciseRowData | null>(null);
  const [replacingExerciseId, setReplacingExerciseId] = useState<number | null>(null);
  const [replaceName, setReplaceName] = useState("");
  const [editing, setEditing] = useState<EditingExercise | null>(null);
  const [editingExerciseDraft, setEditingExerciseDraft] = useState<ExerciseRowData | null>(null);

  const editingId = editing && session ? resolveTempExerciseId(session.sessionId, editing.id) : null;
  const editingPosition = (session?.exercises ?? []).findIndex((ex) => ex.sessionExerciseId === editingId);
  const editingExerciseIdx = editing && editingPosition >= 0 ? editingPosition : null;

  function stopEditing() {
    setEditing(null);
    setEditingExerciseDraft(null);
  }

  async function updateExercise(exerciseIndex: number, { category, equipment, isAssisted }: ExerciseChanges) {
    if (!session) return;
    const exercises = [...(session.exercises ?? [])];
    const target = exercises[exerciseIndex];
    if (!target) return;
    const updated = {
      ...target,
      category: category ?? target.category,
      equipment: equipment ?? target.equipment,
    };
    exercises[exerciseIndex] = isAssisted === undefined ? updated : setExerciseAssisted(updated, isAssisted);
    setSession({ ...session, exercises });
    await saveExercises(exercises);
  }

  async function addExercise(
    nameOverride?: string,
    categoryOverride?: string,
    defaultSets?: number,
    defaultReps?: number,
    equipmentOverride?: string,
    perSideOverride?: boolean,
    isAssistedOverride?: boolean,
    defaultWeight?: number,
    defaultDistance?: number,
    defaultDuration?: number,
    lastSets?: HistorySetInput[],
    defaultRestTime?: number
  ) {
    const name = nameOverride || newExerciseName.trim();
    if (!session || !name) return;
    const cat = categoryOverride || DEFAULT_CATEGORY;
    const eq = equipmentOverride || (!categoryOverride || categoryOverride === "resistance" ? "dumbbell" : "none");

    let historySessionSets: SessionSet[] | null = (lastSets as unknown as SessionSet[]) || null;

    if (!historySessionSets || historySessionSets.length === 0) {
      try {
        const found = await fetchLastCompletedSets(name);
        if (found) historySessionSets = found.lastSession.sets as unknown as SessionSet[];
      } catch (err) {
        console.error("Failed to load progress for added exercise", err);
      }
    }

    if (historySessionSets && historySessionSets.length > 0) {
      setPreviousSetsMap((prev) => ({
        ...prev,
        [name]: historySessionSets!,
      }));
    }

    const initialSets: SessionSet[] =
      historySessionSets && historySessionSets.length > 0
        ? setsFromHistory(historySessionSets)
        : defaultSetList(defaultSets || 3, defaultReps ?? 10, defaultWeight, defaultDistance, defaultDuration);

    const current = sessionRef.current ?? session;
    const exercises = [...(current.exercises ?? [])];
    exercises.push({
      sessionExerciseId: createTempExerciseId(),
      exerciseName: name,
      sortOrder: exercises.length,
      category: cat,
      equipment: eq,
      perSide: perSideOverride ? 1 : 0,
      isAssisted: isAssistedOverride ? 1 : 0,
      restTime: defaultRestTime ?? null,
      sets: initialSets,
    });

    setNewExerciseName("");
    setShowAddExercise(false);
    setSession({ ...current, exercises });
    await saveExercises(exercises);
  }

  async function addExerciseFromDraft(draft: ExerciseRowData) {
    if (!session || !draft.name.trim()) return;
    const exercises = [...(session.exercises ?? [])];
    const { cat, eq } = parseDraftValues(draft);

    exercises.push({
      sessionExerciseId: createTempExerciseId(),
      exerciseName: draft.name.trim(),
      sortOrder: exercises.length,
      category: cat,
      equipment: eq,
      perSide: draft.perSide ? 1 : 0,
      isAssisted: draft.isAssisted ? 1 : 0,
      restTime: parseClock(draft.defaultRestTime) ?? DEFAULT_REST_SECONDS,
      sets: setsFromDraft(draft),
    });

    setUnknownExerciseDraft(null);
    setNewExerciseName("");
    setShowAddExercise(false);
    setSession({ ...session, exercises });
    await saveExercises(exercises);
  }

  async function removeExercise(id: number) {
    if (!session || id == null) return;
    const exercises = (session.exercises ?? []).filter((ex) => ex.sessionExerciseId !== id);
    const reindexed = exercises.map((ex, i) => ({ ...ex, sortOrder: i }));
    setSession({ ...session, exercises: reindexed });
    await saveExercises(reindexed);
  }

  async function replaceExercise(
    exerciseId: number,
    name: string,
    category?: string,
    equipment?: string,
    defaultRestTime?: number,
    defaultWeight?: number,
    defaultDistance?: number,
    defaultDuration?: number,
    perSide?: boolean,
    isAssisted?: boolean,
    lastSets?: HistorySetInput[]
  ) {
    if (!session || !name.trim()) return;

    const trimmedName = name.trim();

    let isKnown = Boolean(category);
    let historySessionSets: SessionSet[] | null = (lastSets as unknown as SessionSet[]) || null;
    let historyCategory: string | undefined = undefined;
    let historyEquipment: string | undefined = undefined;

    if (!historySessionSets || historySessionSets.length === 0) {
      try {
        const found = await fetchLastCompletedSets(trimmedName);
        if (found) {
          isKnown = true;
          historySessionSets = found.lastSession.sets as unknown as SessionSet[];
          if ((found.res as { category?: string }).category) {
            historyCategory = (found.res as { category?: string }).category;
          }
          if (found.lastSession.equipment) {
            historyEquipment = found.lastSession.equipment;
          }
        }
      } catch (err) {
        console.error("Failed to fetch progress during exercise replacement", err);
      }
    }

    if (historySessionSets && historySessionSets.length > 0) {
      setPreviousSetsMap((prev) => ({
        ...prev,
        [trimmedName]: historySessionSets!,
      }));
    }

    if (!isKnown) {
      setReplacingExerciseId(null);
      setReplaceName("");
      setEditingExerciseDraft(
        draftFromSuggestion(
          trimmedName,
          undefined,
          undefined,
          equipment,
          defaultRestTime,
          defaultWeight,
          defaultDistance,
          defaultDuration,
          perSide,
          isAssisted
        )
      );
      setEditing({ id: exerciseId, mode: "replace" });
      return;
    }

    // Exercise IS known: take over settings from last time executed or default template settings
    const cat = category || historyCategory || DEFAULT_CATEGORY;
    const eq = equipment || historyEquipment || "none";
    const isPerSide = perSide ? 1 : 0;

    const initialSets: SessionSet[] =
      historySessionSets && historySessionSets.length > 0
        ? setsFromHistory(historySessionSets)
        : defaultSetList(3, 10, defaultWeight, defaultDistance, defaultDuration);

    const current = sessionRef.current ?? session;
    const currentId = resolveTempExerciseId(current.sessionId, exerciseId);
    const exercises = [...(current.exercises ?? [])];
    const idx = exercises.findIndex((ex) => ex.sessionExerciseId === currentId);
    if (idx === -1) return;
    exercises[idx] = {
      ...exercises[idx],
      exerciseName: trimmedName,
      category: cat,
      equipment: eq,
      perSide: isPerSide,
      isAssisted: isAssisted ? 1 : 0,
      restTime: defaultRestTime ?? null,
      templateExercise: null,
      sets: initialSets,
    };

    setReplacingExerciseId(null);
    setReplaceName("");
    setSession({ ...current, exercises });
    await saveExercises(exercises);
  }

  function startEditingExercise(exIdx: number) {
    const exercise = session?.exercises?.[exIdx];
    if (exercise?.sessionExerciseId == null) return;
    setEditingExerciseDraft(buildEditDraft(exercise));
    setEditing({ id: exercise.sessionExerciseId, mode: "edit" });
  }

  async function saveEditedExercise(draft: ExerciseRowData) {
    if (!session || !editing || editingExerciseIdx === null || !draft.name.trim()) return;
    const exercises = [...(session.exercises ?? [])];
    exercises[editingExerciseIdx] = applyExerciseDraft(exercises[editingExerciseIdx], draft, editing.mode);
    stopEditing();
    setSession({ ...session, exercises });
    await saveExercises(exercises);
  }

  async function moveExerciseUpDirect(idx: number) {
    if (idx === 0) return;
    swapExercises(idx, idx - 1);
  }

  async function moveExerciseDownDirect(idx: number) {
    if (!session || idx === (session.exercises?.length ?? 0) - 1) return;
    swapExercises(idx, idx + 1);
  }

  async function swapExercises(from: number, to: number) {
    if (!session) return;
    const exercises = [...(session.exercises ?? [])];
    const movedItem = exercises[from];
    const movedId = movedItem?.sessionExerciseId ?? to;
    const temp = exercises[from];
    exercises[from] = exercises[to];
    exercises[to] = temp;
    const reindexed = exercises.map((ex, i) => ({ ...ex, sortOrder: i }));
    setSession({ ...session, exercises: reindexed });
    await saveExercises(reindexed);

    scrollToSessionExercise(movedId);
  }

  return {
    newExerciseName,
    setNewExerciseName,
    showAddExercise,
    setShowAddExercise,
    unknownExerciseDraft,
    setUnknownExerciseDraft,
    replacingExerciseId,
    setReplacingExerciseId,
    replaceName,
    setReplaceName,
    editingExerciseIdx,
    stopEditing,
    editingExerciseDraft,
    setEditingExerciseDraft,
    updateExercise,
    addExercise,
    addExerciseFromDraft,
    removeExercise,
    replaceExercise,
    startEditingExercise,
    saveEditedExercise,
    moveExerciseUpDirect,
    moveExerciseDownDirect,
  };
}
