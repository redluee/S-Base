import type { Sport } from "@backend/shared/workout";
import { useState } from "react";
import { api, apiErrorMessage } from "@/lib/api";

export function useSportLog(onChanged: () => void) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const toggle = async (date: string, sport: Sport, logged: boolean) => {
    setBusy(true);
    setError(null);
    try {
      await (logged ? api.workouts.sports.remove(date, sport) : api.workouts.sports.log(date, sport));
      onChanged();
    } catch (failure) {
      setError(apiErrorMessage(failure, "dashboard.sport.saveFailed"));
    } finally {
      setBusy(false);
    }
  };

  return { busy, error, toggle };
}
