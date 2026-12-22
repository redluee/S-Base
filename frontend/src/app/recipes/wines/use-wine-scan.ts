"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { WineScan } from "@backend/types/recipes";
import { api, apiErrorMessage } from "@/lib/api";

export type WineScanStatus = "idle" | "scanning" | "done";

export function useWineScan(onScan: (scan: WineScan) => void) {
  const [status, setStatus] = useState<WineScanStatus>("idle");
  const [error, setError] = useState<string | null>(null);
  const latest = useRef(0);

  useEffect(
    () => () => {
      latest.current = -1;
    },
    [],
  );

  const reset = useCallback(() => {
    latest.current++;
    setStatus("idle");
    setError(null);
  }, []);

  const scan = async (imageUrl: string) => {
    const run = ++latest.current;
    setStatus("scanning");
    setError(null);
    try {
      const result = await api.wines.scan(imageUrl);
      if (run !== latest.current) return;
      onScan(result);
      setStatus("done");
    } catch (err) {
      if (run !== latest.current) return;
      setError(apiErrorMessage(err, "Reading the label failed. Please try again."));
      setStatus("idle");
    }
  };

  return { status, error, scan, reset };
}
