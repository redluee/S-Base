"use client";

import { useCallback, useEffect, useState } from "react";
import { type CoverSettings, coverStorageKey, DEFAULT_COVER, parseCover, serializeCover } from "./cover-settings";

/** The user's cover, kept in this browser. `cover` is null until it has been read, so the default never flashes. */
export function useCover(username: string) {
  const key = coverStorageKey(username);
  const [cover, setCover] = useState<CoverSettings | null>(null);
  const [saved, setSaved] = useState(true);

  useEffect(() => {
    const frame = requestAnimationFrame(() => {
      try {
        setCover(parseCover(localStorage.getItem(key)));
      } catch {
        setCover(DEFAULT_COVER);
      }
    });
    return () => cancelAnimationFrame(frame);
  }, [key]);

  const update = useCallback(
    (next: CoverSettings) => {
      setCover(next);
      try {
        localStorage.setItem(key, serializeCover(next));
        setSaved(true);
      } catch {
        setSaved(false);
      }
    },
    [key],
  );

  return { cover, update, saved };
}
