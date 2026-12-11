"use client";

import { useEffect, useState } from "react";
import { apiErrorMessage } from "@/lib/api/core";
import { recall, remember, sameOrNext } from "./screen-memory";

export interface LibraryQuery<T> {
  data: T | null;
  error: string;
  loading: boolean;
  /** Replace the data locally (optimistic updates); the next load overwrites it. */
  setData: (update: (current: T | null) => T | null) => void;
}

/**
 * Loads data whenever `load` (wrap it in `useCallback`) or `refreshKey` (pass the shell `revision`) changes.
 * Keeps the previous data while reloading so lists do not flash. `load = null` skips loading.
 * With `memoryKey` the last data is kept across remounts (see `screen-memory.ts`): it paints the first frame after Back,
 * and a refetch with the same content keeps the same object.
 */
export function useLibraryQuery<T>(
  load: (() => Promise<T>) | null,
  refreshKey: unknown = null,
  memoryKey?: string,
): LibraryQuery<T> {
  const [state, setState] = useState<{ data: T | null; error: string; pending: boolean }>(() => ({
    data: (memoryKey ? recall<T>(memoryKey) : undefined) ?? null,
    error: "",
    pending: load !== null,
  }));

  useEffect(() => {
    if (!load) return;
    let alive = true;
    load().then(
      (data) => {
        if (!alive) return;
        setState((current) => {
          const next = sameOrNext(current.data, data);
          if (memoryKey) remember(memoryKey, next);
          return { data: next, error: "", pending: false };
        });
      },
      (error: unknown) => {
        if (alive) setState((current) => ({ ...current, error: apiErrorMessage(error, "movies.failed"), pending: false }));
      },
    );
    return () => {
      alive = false;
    };
  }, [load, refreshKey, memoryKey]);

  return {
    data: state.data,
    error: state.error,
    loading: state.pending && state.data === null,
    setData: (update) =>
      setState((current) => {
        const data = update(current.data);
        if (memoryKey) remember(memoryKey, data);
        return { ...current, data };
      }),
  };
}
