import { useEffect, useRef, useState } from "react";
import { fetchLastCompletedSets } from "@/app/workouts/session/workout-session-helpers";
import type { FullWorkoutSession, SessionSet } from "@backend/types/shared";

export function usePreviousSets(session: FullWorkoutSession | null) {
  const [previousSetsMap, setPreviousSetsMap] = useState<Record<string, SessionSet[]>>({});
  const requested = useRef(new Set<string>());
  const names = JSON.stringify([...new Set(session?.exercises?.map((e) => e.exerciseName))]);

  useEffect(() => {
    for (const name of JSON.parse(names) as string[]) {
      if (requested.current.has(name)) continue;
      requested.current.add(name);
      fetchLastCompletedSets(name)
        .then((found) => {
          if (!found) return;
          const sets = found.lastSession.sets.filter((set) => set.completed === 1);
          setPreviousSetsMap((prev) => ({ ...prev, [name]: sets }));
        })
        .catch((err) => {
          requested.current.delete(name);
          console.error("Failed to load prev sets for", name, err);
        });
    }
  }, [names]);

  return [previousSetsMap, setPreviousSetsMap] as const;
}
