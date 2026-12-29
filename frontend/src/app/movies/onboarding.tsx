"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import type { MovieSummary } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { MovieArt } from "./movie-art";
import { onboardingAction, type OnboardingAnswer } from "./onboarding-keys";
import { OnboardingRating } from "./onboarding-rating";
import { recMeta } from "./rec-meta";
import { Sheet } from "./sheet";
import { Action, EmptyNote, Notice } from "./ui";

/**
 * Cold-start onboarding: one movie at a time (image, Gezien + rating / Gezien zonder cijfer / Niet gezien /
 * Niet interessant), fast and keyboard-friendly. Opened from the onboarding card on Voor jou.
 */
export interface OnboardingProps {
  open: boolean;
  onClose: () => void;
  /** Called once when the sheet closes, if any answer changed the library. */
  onChanged: () => void;
}

const ONBOARDING_BATCH = 20;

export function Onboarding({ open, onClose, onChanged }: OnboardingProps) {
  const [movies, setMovies] = useState<MovieSummary[] | null>(null);
  const [index, setIndex] = useState(0);
  const [answered, setAnswered] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [wasOpen, setWasOpen] = useState(open);
  const changed = useRef(false);

  if (open !== wasOpen) {
    setWasOpen(open);
    if (open) {
      setMovies(null);
      setIndex(0);
      setAnswered(0);
      setError("");
    }
  }

  useEffect(() => {
    if (!open) return;
    let cancelled = false;
    moviesApi
      .onboarding(ONBOARDING_BATCH)
      .then((list) => {
        if (!cancelled) setMovies(list);
      })
      .catch((err: unknown) => {
        if (!cancelled) setError(apiErrorMessage(err, "movies.failed"));
      });
    return () => {
      cancelled = true;
    };
  }, [open]);

  const close = useCallback(() => {
    onClose();
    if (changed.current) {
      changed.current = false;
      onChanged();
    }
  }, [onChanged, onClose]);

  const movie = movies?.[index] ?? null;

  const answer = useCallback(
    async (choice: OnboardingAnswer) => {
      if (!movie || busy) return;
      setBusy(true);
      try {
        if (choice.kind === "rate") await moviesApi.addWatch(movie.tconst, { watchedOn: null, rating: choice.rating });
        if (choice.kind === "seen") await moviesApi.addWatch(movie.tconst, { watchedOn: null });
        if (choice.kind === "dismiss") await moviesApi.dismiss(movie.tconst);
        if (choice.kind !== "skip") {
          changed.current = true;
          setAnswered((value) => value + 1);
        }
        setError("");
        setIndex((value) => value + 1);
      } catch (err) {
        setError(apiErrorMessage(err, "movies.failed"));
      } finally {
        setBusy(false);
      }
    },
    [busy, movie],
  );

  useEffect(() => {
    if (!open || !movie) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.metaKey || event.ctrlKey || event.altKey || event.repeat) return;
      const target = event.target as HTMLElement | null;
      if (target?.closest("input, textarea, select")) return;
      const choice = onboardingAction(event.key);
      if (!choice) return;
      event.preventDefault();
      void answer(choice);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [answer, movie, open]);

  const total = movies?.length ?? 0;
  const done = movies !== null && index >= total;
  const progress = total === 0 ? 0 : Math.min(index, total) / total;

  return (
    <Sheet
      open={open}
      onClose={close}
      title={t("movies.onboarding.title")}
      caption={
        movie ? t("movies.onboarding.caption", { current: String(index + 1), total: String(total) }) : undefined
      }
    >
      {error && !movie && <Notice error>{error}</Notice>}
      {movies === null && !error && <div role="status" aria-label={t("movies.loading")} className="aspect-video animate-pulse rounded-mov-group bg-mov-raised" />}
      {movies !== null && total === 0 && <EmptyNote>{t("movies.onboarding.empty")}</EmptyNote>}

      {total > 0 && (
        <div
          role="progressbar"
          aria-label={t("movies.onboarding.progress")}
          aria-valuemin={0}
          aria-valuemax={total}
          aria-valuenow={Math.min(index, total)}
          className="h-1.5 shrink-0 overflow-hidden rounded-full bg-mov-raised"
        >
          <div
            style={{ width: `${progress * 100}%` }}
            className="h-full rounded-full bg-mov-accent transition-[width] duration-500 ease-mov-out"
          />
        </div>
      )}

      {movie && (
        <div key={movie.tconst} className="flex flex-col gap-5 animate-mov-swipe">
          <div className="flex flex-col gap-3">
            <MovieArt movie={movie} variant="banner" size="w780" className="aspect-video w-full rounded-mov-group" />
            <div className="flex flex-col gap-1">
              <h3 className="font-mov-display text-mov-amount text-mov-strong">{movie.title}</h3>
              <p className="text-mov-meta text-mov-muted">{recMeta(movie)}</p>
            </div>
          </div>

          <OnboardingRating disabled={busy} onRate={(rating) => void answer({ kind: "rate", rating })} />
          {error && <Notice error>{error}</Notice>}

          <div className="flex flex-col gap-2.5 sm:flex-row [&>button]:sm:flex-auto [&>button]:sm:px-4">
            <Action variant="secondary" disabled={busy} onClick={() => void answer({ kind: "seen" })}>
              {t("movies.onboarding.seenNoRating")}
            </Action>
            <Action variant="secondary" disabled={busy} onClick={() => void answer({ kind: "skip" })}>
              {t("movies.onboarding.skip")}
            </Action>
            <Action variant="ghost" disabled={busy} onClick={() => void answer({ kind: "dismiss" })}>
              {t("movies.onboarding.dismiss")}
            </Action>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-mov-muted">
            <span className="mov-num tabular-nums">{t("movies.onboarding.rated", { count: String(answered) })}</span>
            <span className="hidden sm:inline">{t("movies.onboarding.shortcuts")}</span>
          </div>
        </div>
      )}

      {done && total > 0 && (
        <div className="flex flex-col items-start gap-3 animate-mov-rise">
          <h3 className="font-mov-display text-mov-amount text-mov-strong">{t("movies.onboarding.done.title")}</h3>
          <p className="text-mov-body text-mov-subtle">
            {answered === 0
              ? t("movies.onboarding.done.bodyNone")
              : answered === 1
                ? t("movies.onboarding.done.bodyOne")
                : t("movies.onboarding.done.body", { count: String(answered) })}
          </p>
          <Action onClick={close}>{t("movies.onboarding.done.action")}</Action>
        </div>
      )}
    </Sheet>
  );
}
