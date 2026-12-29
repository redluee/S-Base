"use client";

import { useState, type FormEvent, type RefObject } from "react";
import { ArrowLeft } from "lucide-react";
import { today } from "@backend/shared/dates";
import { isValidWatchDate, MOVIE_NOTE_MAX } from "@backend/shared/movies";
import type { MovieEntryState, MovieSummary } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import {
  LOG_WHEN_OPTIONS,
  MIN_WATCH_DATE,
  movieMeta,
  previousDay,
  RATING_VALUES,
  ratingWordKey,
  watchDateFor,
  type LogWhen,
} from "./library-format";
import { HeartIcon } from "./heart-icon";
import { MovieArt } from "./movie-art";
import { Segmented } from "./segmented";
import { Action, Notice, cx, inputClass } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";

export interface LogFormProps {
  movie: MovieSummary;
  /** Whether the movie is already a favourite; the toggle starts there and only a change is sent. */
  initialFavourite?: boolean;
  /** Back to the search results; absent when the sheet was opened for a preselected movie. */
  onBack?: () => void;
  /** Called after `POST /movies/movie/:tconst/watches` succeeded. */
  onSaved: (state: MovieEntryState) => void;
  /** Wraps the "Wanneer" control, so the sheet can focus its first segment instead of a text field. */
  whenRef?: RefObject<HTMLDivElement | null>;
}

const eyebrow = "mov-eyebrow-sm text-mov-muted";

const whenLabels: Record<LogWhen, { label: string; full?: string }> = {
  today: { label: "movies.log.when.today" },
  yesterday: { label: "movies.log.when.yesterday" },
  pick: { label: "movies.log.when.pick", full: "movies.log.when.pickFull" },
  unknown: { label: "movies.log.when.unknown", full: "movies.log.when.unknownFull" },
};

const dotDelays = ["delay-0", "delay-[40ms]", "delay-[80ms]", "delay-[120ms]", "delay-[160ms]"];

/**
 * The log form: Wanneer (Vandaag / Gisteren / Kies datum / Onbekend), Cijfer (5 shapes + word), Favoriet,
 * "Alleen als gezien markeren", Notitie and "Opslaan bij gezien". Saving hands the new state to `onSaved`.
 */
export function LogForm({ movie, initialFavourite = false, onBack, onSaved, whenRef }: LogFormProps) {
  const [when, setWhen] = useState<LogWhen>("unknown");
  const [picked, setPicked] = useState(() => previousDay(today()));
  const [rating, setRating] = useState<number | null>(null);
  const [skipRating, setSkipRating] = useState(false);
  const [favourite, setFavourite] = useState(initialFavourite);
  const [note, setNote] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (saving) return;
    const watchedOn = watchDateFor(when, picked);
    if (watchedOn !== null && !isValidWatchDate(watchedOn, today())) {
      setError(t("movies.invalidDate"));
      return;
    }
    setSaving(true);
    setError("");
    try {
      const state = await moviesApi.addWatch(movie.tconst, {
        watchedOn,
        note: note.trim() || null,
        ...(skipRating || rating === null ? {} : { rating }),
        ...(favourite === initialFavourite ? {} : { favourite }),
      });
      onSaved(state);
    } catch (err) {
      setError(apiErrorMessage(err, "movies.failed"));
      setSaving(false);
    }
  }

  const header = (
    <div className="flex items-center gap-3.5">
      <MovieArt movie={movie} className="h-[68px] w-12 rounded-[12px]" />
      <div className="flex min-w-0 flex-1 flex-col gap-1.5">
        <span className={eyebrow}>{t("movies.log.eyebrow")}</span>
        <p className="font-mov-display text-[22px] leading-[1.1] font-bold text-mov-fg">{movie.title}</p>
        {movieMeta(movie) && <span className="text-xs text-mov-muted">{movieMeta(movie)}</span>}
      </div>
    </div>
  );

  return (
    <form onSubmit={submit} className="flex flex-col gap-[22px]" noValidate>
      {onBack && (
        <Action variant="ghost" size="sm" onClick={onBack} className="-ml-2 self-start px-3">
          <ArrowLeft className="size-4" aria-hidden="true" />
          {t("movies.log.otherMovie")}
        </Action>
      )}
      {header}

      <div ref={whenRef} className="flex flex-col gap-2.5">
        <span className={eyebrow}>{t("movies.log.when")}</span>
        <Segmented
          label={t("movies.log.when")}
          value={when}
          onChange={setWhen}
          options={LOG_WHEN_OPTIONS.map((value) => ({
            value,
            label: t(whenLabels[value].label),
            fullLabel: whenLabels[value].full ? t(whenLabels[value].full) : undefined,
          }))}
        />
        {when === "pick" && (
          <label className="flex flex-col gap-1.5">
            <span className="sr-only">{t("movies.log.date")}</span>
            <input
              type="date"
              value={picked}
              min={MIN_WATCH_DATE}
              max={today()}
              required
              onChange={(event) => setPicked(event.target.value)}
              className={inputClass}
            />
          </label>
        )}
      </div>

      <RatingPicker rating={rating} skipped={skipRating} onChange={setRating} />
      <FavouriteToggle on={favourite} onToggle={() => setFavourite((value) => !value)} />

      <button
        type="button"
        role="switch"
        aria-checked={skipRating}
        onClick={() => setSkipRating((value) => !value)}
        className="mov-focus flex min-h-14 cursor-pointer items-center gap-3.5 rounded-mov-group bg-mov-raised px-4 py-2 text-left"
      >
        <span className="flex flex-1 flex-col gap-0.5">
          <span className="text-sm font-semibold text-mov-fg">{t("movies.log.onlyWatched")}</span>
          <span className="text-xs text-mov-muted">{t("movies.log.onlyWatchedHint")}</span>
        </span>
        <span
          aria-hidden="true"
          className={cx(
            "relative h-8 w-[52px] shrink-0 rounded-full transition-colors duration-300",
            skipRating ? "bg-mov-accent" : "bg-mov-bg",
          )}
        >
          <span
            className={cx(
              "absolute top-1 left-1 size-6 rounded-full transition-[translate,background-color] duration-500 ease-mov-press",
              skipRating ? "translate-x-5 bg-mov-bg" : "bg-mov-muted",
            )}
          />
        </span>
      </button>

      <label className="flex flex-col gap-2.5">
        <span className={eyebrow}>{t("movies.log.note")}</span>
        <input
          type="text"
          value={note}
          maxLength={MOVIE_NOTE_MAX}
          placeholder={t("movies.log.notePlaceholder")}
          onChange={(event) => setNote(event.target.value)}
          className={inputClass}
        />
      </label>

      {error && <Notice error>{error}</Notice>}

      <div className="flex flex-col gap-2.5">
        <Action type="submit" size="lg" disabled={saving} className="h-14 w-full">
          {saving ? t("movies.log.saving") : t("movies.log.save")}
        </Action>
        <span className="text-center text-xs text-mov-muted">{t("movies.log.saveHint")}</span>
      </div>
    </form>
  );
}

function FavouriteToggle({ on, onToggle }: { on: boolean; onToggle: () => void }) {
  return (
    <button
      type="button"
      aria-pressed={on}
      onClick={onToggle}
      className="mov-focus flex min-h-14 cursor-pointer items-center gap-3.5 rounded-mov-group bg-mov-raised px-4 py-2 text-left"
    >
      <HeartIcon filled={on} className={cx("size-6 shrink-0", on ? "text-mov-art-pink" : "text-mov-muted")} />
      <span className="flex flex-1 flex-col gap-0.5">
        <span className="text-sm font-semibold text-mov-fg">{t("movies.favourite.toggle")}</span>
        <span className="text-xs text-mov-muted">{t(on ? "movies.favourite.onHint" : "movies.favourite.offHint")}</span>
      </span>
    </button>
  );
}

function RatingPicker({
  rating,
  skipped,
  onChange,
}: {
  rating: number | null;
  skipped: boolean;
  onChange: (rating: number) => void;
}) {
  const shown = skipped ? null : rating;
  return (
    <div className={cx("flex flex-col gap-3.5 transition-opacity duration-300", skipped && "opacity-30")}>
      <div className="flex items-end justify-between gap-3">
        <div className="flex flex-col gap-2">
          <span className={eyebrow}>{t("movies.log.rating")}</span>
          <span aria-live="polite" className="text-mov-body font-semibold text-mov-fg">
            {t(skipped ? "movies.log.rating.skipped" : ratingWordKey(rating, "movies.log.rating.none"))}
          </span>
        </div>
        <div
          aria-hidden="true"
          className={cx("mov-num text-[56px] leading-[0.9] tracking-[-0.03em]", shown ? "text-mov-art-amber" : "text-mov-muted")}
        >
          {shown ?? "–"}
          <span className="text-[22px] tracking-normal text-mov-muted">/5</span>
        </div>
      </div>
      <div role="group" aria-label={t("movies.rating.group")} className="flex justify-between gap-1">
        {RATING_VALUES.map((value) => (
          <RatingShape
            key={value}
            value={value}
            on={shown !== null && value <= shown}
            pressed={shown === value}
            disabled={skipped}
            onPick={() => onChange(value)}
          />
        ))}
      </div>
    </div>
  );
}

function RatingShape({
  value,
  on,
  pressed,
  disabled,
  onPick,
}: {
  value: number;
  on: boolean;
  pressed: boolean;
  disabled: boolean;
  onPick: () => void;
}) {
  const press = usePress(disabled);
  return (
    <button
      type="button"
      aria-label={t("movies.rating.value", { n: String(value), word: t(ratingWordKey(value, "")) })}
      aria-pressed={pressed}
      disabled={disabled}
      onClick={onPick}
      {...mergePress(press, {})}
      className="mov-press mov-focus flex size-14 cursor-pointer items-center justify-center rounded-full bg-mov-raised disabled:cursor-not-allowed"
    >
      <span
        aria-hidden="true"
        className={cx(
          "block rounded-full bg-mov-art-amber transition-[width,height,opacity] duration-500 ease-mov-press",
          dotDelays[value - 1],
          on ? "size-10" : "size-5 opacity-40",
        )}
      />
    </button>
  );
}
