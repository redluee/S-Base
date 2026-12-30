import type { FullWorkoutSession } from "@backend/types/shared";

export function cleanSessionForExport(session: FullWorkoutSession) {
  const cleaned: Record<string, unknown> = {
    name: session.name || "Workout Session",
  };
  if (session.notes) cleaned.notes = session.notes;

  if (Array.isArray(session.exercises)) {
    cleaned.exercises = session.exercises.map((ex) => {
      const cleanedEx: Record<string, unknown> = {
        exerciseName: ex.exerciseName,
      };
      if (ex.category) cleanedEx.category = ex.category;
      if (ex.equipment) cleanedEx.equipment = ex.equipment;
      if (ex.perSide) cleanedEx.perSide = Number(ex.perSide);

      if (Array.isArray(ex.sets)) {
        cleanedEx.sets = ex.sets.map((s) => {
          const cleanedSet: Record<string, unknown> = {
            setNumber: s.setNumber,
          };
          if (s.reps != null) cleanedSet.reps = s.reps;
          if (s.weight != null && s.weight !== 0) cleanedSet.weight = s.weight;
          if (s.distance != null && s.distance > 0) cleanedSet.distance = s.distance;
          if (s.duration != null && s.duration > 0) cleanedSet.duration = s.duration;
          return cleanedSet;
        });
      }

      return cleanedEx;
    });
  }

  return cleaned;
}
