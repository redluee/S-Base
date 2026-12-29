"use client";

import { useEffect, useEffectEvent, useState } from "react";
import { api } from "@/lib/api";
import { waitUntilBack } from "@/lib/wait-until-back";

const CHECK_EVERY_MS = 3_000;
const RETRY_AGAIN_AFTER_MS = 30_000;

let lastRetry = Number.NEGATIVE_INFINITY;

/** Tries again by itself once the server answers. Says whether it is waiting for the server. */
export function useRetryWhenBack(retry: () => void, error: unknown): boolean {
  const [waiting, setWaiting] = useState(false);
  const tryAgain = useEffectEvent(() => {
    lastRetry = Date.now();
    setWaiting(false);
    retry();
  });

  useEffect(
    () =>
      waitUntilBack({
        isUp: () => api.health().then(
          () => true,
          () => false,
        ),
        everyMs: CHECK_EVERY_MS,
        onDown: () => setWaiting(true),
        onUp: (wasDown) => {
          if (wasDown || Date.now() - lastRetry > RETRY_AGAIN_AFTER_MS) tryAgain();
        },
      }),
    [error],
  );
  return waiting;
}
