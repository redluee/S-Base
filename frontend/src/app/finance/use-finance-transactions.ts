"use client";

import { useCallback, useMemo, useRef, useState } from "react";
import type { FinanceTransaction } from "@backend/types/finance";
import { financeApi } from "@/lib/api/finance";
import { loadFinanceTransactions, transactionRangeKey, type FinanceTransactionPageLoader } from "./lib/finance-transactions";
import { errorText } from "./ui";

/** Transactions of the selected period, shared by Overview (scrub card) and Activity. */
export interface FinanceTransactionsState {
  /** Range the state belongs to (the dashboard's startDate/endDate). */
  start: string;
  end: string;
  /** All transactions of the range, or null until loaded (or on error). */
  entries: FinanceTransaction[] | null;
  /** True until the range has loaded or failed. Only meaningful after `load()` was called. */
  loading: boolean;
  /** Translated error text, "" when fine. Retry with `invalidateTransactions()`. */
  error: string;
  /**
   * Starts loading the range unless it is cached or in flight. Idempotent; safe to call from an effect.
   * Its identity changes when the range changes or the cache is invalidated, so
   * `useEffect(() => transactions.load(), [transactions.load])` keeps a mounted screen loaded.
   */
  load: () => void;
}

interface Result {
  entries: FinanceTransaction[] | null;
  error: string;
}

const MAX_CACHED_RANGES = 8;

/** Loads each range once and caches it until `invalidate()`; responses of an older cache generation are dropped. */
export function useFinanceTransactions(
  start: string,
  end: string,
  loadPage: FinanceTransactionPageLoader = financeApi.transactions,
): { transactions: FinanceTransactionsState; invalidate: () => void } {
  const key = transactionRangeKey(start, end);
  const [store, setStore] = useState<{ generation: number; results: ReadonlyMap<string, Result> }>(() => ({
    generation: 0,
    results: new Map(),
  }));
  const generation = useRef(0);
  const requested = useRef(new Set<string>());
  const current = store.generation;

  const load = useCallback(() => {
    if (!start || !end) return;
    const token = `${current}|${key}`;
    if (current !== generation.current || requested.current.has(token)) return;
    requested.current.add(token);
    const stale = () => generation.current !== current;
    const save = (result: Result) => {
      if (stale()) return;
      setStore((value) => {
        if (value.generation !== current) return value;
        const results = new Map(value.results);
        results.delete(key);
        results.set(key, result);
        while (results.size > MAX_CACHED_RANGES) results.delete(results.keys().next().value as string);
        return { generation: current, results };
      });
    };
    loadFinanceTransactions(start, end, loadPage, stale).then(
      (entries) => {
        if (entries) save({ entries, error: "" });
      },
      (error: unknown) => save({ entries: null, error: errorText(error) }),
    );
  }, [start, end, key, current, loadPage]);

  const invalidate = useCallback(() => {
    generation.current++;
    requested.current.clear();
    setStore({ generation: generation.current, results: new Map() });
  }, []);

  const result = store.results.get(key);
  const transactions = useMemo<FinanceTransactionsState>(
    () => ({ start, end, entries: result?.entries ?? null, loading: !result, error: result?.error ?? "", load }),
    [start, end, result, load],
  );
  return { transactions, invalidate };
}
