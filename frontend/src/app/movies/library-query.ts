"use client";

import { useEffect, useState } from "react";
import { apiErrorMessage } from "@/lib/api/core";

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
 */
export function useLibraryQuery<T>(load: (() => Promise<T>) | null, refreshKey: unknown = null): LibraryQuery<T> {
  const [state, setState] = useState<{ data: T | null; error: string; pending: boolean }>({
    data: null,
    error: "",
    pending: load !== null,
  });

  useEffect(() => {
    if (!load) return;
    let alive = true;
    load().then(
      (data) => {
        if (alive) setState({ data, error: "", pending: false });
      },
      (error: unknown) => {
        if (alive) setState((current) => ({ ...current, error: apiErrorMessage(error, "movies.failed"), pending: false }));
      },
    );
    return () => {
      alive = false;
    };
  }, [load, refreshKey]);

  return {
    data: state.data,
    error: state.error,
    loading: state.pending && state.data === null,
    setData: (update) => setState((current) => ({ ...current, data: update(current.data) })),
  };
}
