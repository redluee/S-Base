"use client";

import type { DashboardPulse } from "@backend/types/dashboard";
import { useEffect } from "react";
import { api } from "@/lib/api";
import { useServerState } from "@/lib/use-server-state";

const INTERVAL_MS = 3000;

/** The system figures, read again every few seconds while `live` and the page is in view. */
export function useLivePulse(pulse: DashboardPulse | undefined, live: boolean): DashboardPulse | undefined {
  const [current, setCurrent] = useServerState(pulse);

  useEffect(() => {
    if (!live) return;
    let timeout: number;
    let stopped = false;
    const poll = async () => {
      if (document.visibilityState === "visible") {
        try {
          const next = await api.dashboard.pulse();
          if (!stopped) setCurrent(next);
        } catch (error) {
          console.error("Could not read the system figures", error);
        }
      }
      if (!stopped) timeout = window.setTimeout(poll, INTERVAL_MS);
    };
    timeout = window.setTimeout(poll, INTERVAL_MS);
    return () => {
      stopped = true;
      window.clearTimeout(timeout);
    };
  }, [live, setCurrent]);

  return current;
}
