"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { MovieRecommendations } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { recall, remember, sameOrNext } from "./screen-memory";

interface Loaded {
  key: string;
  value: MovieRecommendations;
}

/**
 * Loads `/movies/recommendations` for the genre ("" = all) and refetches when `revision` changes,
 * except for revisions this screen caused itself (`markOwnChange`), so a saved hero does not vanish.
 */
export function useRecommendations(genre: string, revision: number) {
  const [loaded, setLoaded] = useState<Loaded | null>(() => {
    const kept = recall<MovieRecommendations>(`voorJou.recommendations.${genre}`);
    return kept ? { key: genre, value: kept } : null;
  });
  const [error, setError] = useState("");
  const [attempt, setAttempt] = useState(0);
  const ownRevision = useRef<number | null>(null);
  const shownRevision = useRef(revision);
  const key = genre;

  useEffect(() => {
    if (revision !== shownRevision.current && ownRevision.current === revision) {
      shownRevision.current = revision;
      return;
    }
    shownRevision.current = revision;
    let cancelled = false;
    moviesApi
      .recommendations(genre ? { genre } : {})
      .then((value) => {
        if (cancelled) return;
        setLoaded((current) => {
          const next = sameOrNext(current?.key === key ? current.value : null, value);
          remember(`voorJou.recommendations.${key}`, next);
          return current?.key === key && current.value === next ? current : { key, value: next };
        });
        setError("");
      })
      .catch((err: unknown) => {
        if (!cancelled) setError(apiErrorMessage(err, "movies.failed"));
      });
    return () => {
      cancelled = true;
    };
  }, [genre, key, revision, attempt]);

  const markOwnChange = useCallback(() => {
    ownRevision.current = shownRevision.current + 1;
  }, []);
  const retry = useCallback(() => setAttempt((value) => value + 1), []);

  return {
    data: loaded?.value ?? null,
    dataGenre: loaded?.key ?? "",
    loading: loaded?.key !== key && !error,
    error,
    retry,
    markOwnChange,
  };
}
