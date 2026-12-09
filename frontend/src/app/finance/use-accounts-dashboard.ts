"use client";

import { useEffect, useState } from "react";
import type { FinanceDashboard, FinanceData, FinancePeriod } from "@backend/types/finance";
import { financeApi } from "@/lib/api/finance";
import { errorText } from "./ui";

interface Loaded {
  source: FinanceData;
  key: string;
  report: FinanceDashboard | null;
  error: string | null;
}

/**
 * A dashboard the Accounts screen loads itself (only while `enabled`). Reloads when `data` changes, keeps the
 * previous report visible meanwhile, drops stale responses, and exposes the error with a retry.
 */
export function useAccountsDashboard(period: FinancePeriod, today: string, data: FinanceData, enabled: boolean) {
  const key = `${period}|${today}`;
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!enabled) return;
    let current = true;
    financeApi.dashboard(period, today).then(
      (report) => {
        if (current) setLoaded({ source: data, key, report, error: null });
      },
      (failure: unknown) => {
        if (current)
          setLoaded((previous) => ({
            source: data,
            key,
            report: previous?.key === key ? previous.report : null,
            error: errorText(failure),
          }));
      },
    );
    return () => {
      current = false;
    };
  }, [enabled, period, today, key, data, attempt]);

  const usable = loaded?.key === key ? loaded : null;
  const fresh = usable?.source === data;
  return {
    report: usable?.report ?? null,
    error: fresh ? (usable?.error ?? null) : null,
    retry: () => {
      setLoaded((previous) => previous && { ...previous, error: null });
      setAttempt((value) => value + 1);
    },
  };
}
