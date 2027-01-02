"use client";

import { MOVIE_RATING_MAX } from "@backend/shared/movies";
import { t } from "@/lib/lang";
import { RATING_VALUES, ratingWordKey } from "./library-format";
import { cx } from "./ui";

/** The user's rating on the detail page: five amber dots that grow up to the picked value, plus its word. */
export function DetailRating({
  rating,
  busy,
  onChange,
}: {
  rating: number | null;
  busy: boolean;
  onChange: (rating: number | null) => void;
}) {
  return (
    <section className="flex flex-col gap-4 rounded-mov-card bg-mov-surface p-5">
      <div className="flex items-baseline justify-between gap-3">
        <div className="flex flex-col gap-1.5">
          <span className="mov-eyebrow-sm text-mov-muted">{t("movies.detail.rating")}</span>
          <span aria-live="polite" className="text-mov-body font-semibold text-mov-fg">
            {t(ratingWordKey(rating, "movies.detail.ratingNone"))}
          </span>
        </div>
        <span className="mov-num text-mov-stat">
          <span className={rating === null ? "text-mov-muted" : "text-mov-art-amber"}>{rating ?? "–"}</span>
          <span className="text-mov-muted">/{MOVIE_RATING_MAX}</span>
        </span>
      </div>
      <div role="group" aria-label={t("movies.rating.group")} className="flex justify-between">
        {RATING_VALUES.map((value) => {
          const on = rating !== null && value <= rating;
          return (
            <button
              key={value}
              type="button"
              aria-pressed={rating === value}
              aria-label={t("movies.rating.value", { n: String(value), word: t(ratingWordKey(value, "")) })}
              disabled={busy}
              onClick={() => onChange(value)}
              className="mov-focus flex size-12 cursor-pointer items-center justify-center rounded-full disabled:cursor-wait"
            >
              <span
                aria-hidden="true"
                className={cx(
                  "block rounded-full transition-all duration-500 ease-mov-bounce",
                  on ? "size-10 bg-mov-art-amber" : "size-5 bg-mov-art-amber/40 light:bg-mov-art-amber/65",
                )}
              />
            </button>
          );
        })}
      </div>
      {rating !== null && (
        <button
          type="button"
          disabled={busy}
          onClick={() => onChange(null)}
          className="mov-focus -my-2 min-h-11 cursor-pointer self-start rounded-full px-1 text-mov-meta font-semibold text-mov-muted hover:text-mov-fg disabled:cursor-wait"
        >
          {t("movies.detail.ratingClear")}
        </button>
      )}
    </section>
  );
}
