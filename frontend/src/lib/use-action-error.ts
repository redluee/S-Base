"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { apiErrorMessage } from "@/lib/api";
import { lastStartedRequest, onSaved } from "@/lib/api/saved-signal";

/** The message of a failed action. It goes away by itself once an action that started later succeeds. */
export function useActionError() {
  const [error, setError] = useState<string | null>(null);
  const reportedAt = useRef(0);

  useEffect(
    () =>
      onSaved((startedAt) => {
        if (startedAt > reportedAt.current) setError(null);
      }),
    [],
  );

  const report = useCallback((err: unknown, fallbackKey: string) => {
    reportedAt.current = lastStartedRequest();
    setError(apiErrorMessage(err, fallbackKey));
  }, []);
  const clear = useCallback(() => setError(null), []);
  return { error, report, clear };
}
