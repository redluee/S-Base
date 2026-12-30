import type { SportInput } from "@backend/types/workout";
import { useState } from "react";
import { api, apiErrorMessage } from "@/lib/api";

export function useSports(onChanged: () => void) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const run = async (action: () => Promise<unknown>) => {
    setBusy(true);
    setError(null);
    try {
      await action();
      onChanged();
      return true;
    } catch (failure) {
      setError(apiErrorMessage(failure, "dashboard.sport.saveFailed"));
      return false;
    } finally {
      setBusy(false);
    }
  };

  const { sports } = api.workouts;
  return {
    busy,
    error,
    clearError: () => setError(null),
    toggle: (date: string, sportId: number, logged: boolean) =>
      run(() => (logged ? sports.unlog(date, sportId) : sports.log(date, sportId))),
    save: (input: SportInput, sportId?: number) =>
      run(() => (sportId === undefined ? sports.create(input) : sports.update(sportId, input))),
    remove: (sportId: number) => run(() => sports.remove(sportId)),
  };
}

export type SportActions = ReturnType<typeof useSports>;
