"use client";

import Link from "next/link";
import type { MovieSummary, Recommendation } from "@backend/types/movies";
import { t } from "@/lib/lang";
import { MovieArt } from "./movie-art";
import { recMeta } from "./rec-meta";
import { CheckIcon, PlusIcon, movieInk, recHref, useCountUp } from "./rec-shared";
import { Action, cx } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";

const linkButton =
  "mov-press mov-focus inline-flex h-12 shrink-0 items-center justify-center rounded-full bg-mov-raised px-6 text-sm font-semibold text-mov-fg";

/** The overview, when the recommendation carries one (desktop only). */
function movieOverview(movie: MovieSummary): string | null {
  return "overview" in movie && typeof movie.overview === "string" && movie.overview ? movie.overview : null;
}

/** The top match: art, counting match %, title, meta, overview (desktop), Watchlist toggle, Details (and Gezien on desktop). */
export function VoorJouHero({
  recommendation,
  saved,
  busy,
  coldStart,
  onToggleSave,
  onWatched,
}: {
  recommendation: Recommendation;
  saved: boolean;
  busy: boolean;
  coldStart: boolean;
  onToggleSave: () => void;
  onWatched: (movie: MovieSummary) => void;
}) {
  const { movie, match } = recommendation;
  const percent = useCountUp(match.percent);
  const overview = movieOverview(movie);
  const ink = movieInk(movie.tconst);
  const detailsPress = usePress();
  return (
    <article className="relative isolate flex flex-col gap-[18px] overflow-hidden rounded-mov-card bg-mov-surface p-5 animate-mov-rise lg:flex-row lg:items-center lg:gap-8 lg:p-7">
      <div aria-hidden="true" className={cx("absolute -top-[110px] -right-[120px] -z-10 size-[300px] rounded-full opacity-[0.12] lg:-top-[220px] lg:-right-40 lg:size-[520px] lg:opacity-10", ink)} />
      <div aria-hidden="true" className={cx("absolute right-6 -bottom-[50px] -z-10 size-[130px] rotate-[18deg] rounded-[28px] opacity-[0.07] lg:right-[220px] lg:-bottom-[110px] lg:size-[200px] lg:rounded-[40px]", ink)} />

      <div className="flex items-start gap-[18px] lg:contents">
        <MovieArt
          movie={movie}
          variant="poster"
          size="w780"
          className="h-[148px] w-[104px] rounded-mov-tile lg:h-[284px] lg:w-[200px] lg:rounded-[20px]"
        />
        <div className="flex min-w-0 flex-1 flex-col gap-2 pt-1 lg:hidden">
          <span className="mov-eyebrow-sm text-mov-muted">{t(coldStart ? "movies.voorJou.topPick" : "movies.voorJou.topMatch")}</span>
          <MatchNumber percent={percent} final={match.percent} />
        </div>
      </div>

      <div className="flex min-w-0 flex-col gap-1.5 lg:flex-1 lg:basis-[280px] lg:gap-3.5">
        <span className="mov-eyebrow-sm hidden text-mov-muted lg:block">
          {t(coldStart ? "movies.voorJou.topPick" : "movies.voorJou.topMatchDesktop")}
        </span>
        <h2 className="font-mov-display text-[28px] leading-[1.1] font-bold text-mov-strong break-words hyphens-auto lg:line-clamp-3 lg:text-[clamp(32px,3.2vw,44px)] lg:leading-[1.02] lg:tracking-[-0.02em]">
          {movie.title}
        </h2>
        <p className="text-mov-meta text-mov-muted lg:text-sm">{recMeta(movie)}</p>
        {overview && <p className="hidden max-w-[460px] text-mov-body text-mov-soft lg:line-clamp-3">{overview}</p>}
        <div className="mt-3 flex gap-2.5 lg:mt-1.5 lg:flex-wrap">
          <Action
            variant={saved ? "primary" : "secondary"}
            aria-pressed={saved}
            disabled={busy}
            onClick={onToggleSave}
            className={cx("flex-1 lg:flex-none", !saved && "lg:bg-mov-light lg:text-mov-light-ink")}
          >
            {saved ? <CheckIcon /> : <PlusIcon />}
            <span className="lg:hidden">{t(saved ? "movies.voorJou.onWatchlist" : "movies.voorJou.watchlist")}</span>
            <span className="hidden lg:inline">{t(saved ? "movies.voorJou.onWatchlist" : "movies.voorJou.addWatchlist")}</span>
          </Action>
          <Link href={recHref(movie.tconst)} {...mergePress(detailsPress, {})} className={cx(linkButton, "flex-1 lg:flex-none")}>
            {t("movies.voorJou.details")}
          </Link>
          <Action variant="secondary" onClick={() => onWatched(movie)} className="max-lg:hidden">
            {t("movies.voorJou.markWatched")}
          </Action>
        </div>
      </div>

      <div className="hidden shrink-0 flex-col items-end gap-2 pr-2 lg:flex">
        <span aria-hidden="true" className="mov-num text-[112px] leading-[0.85] tracking-[-0.05em] text-mov-accent">
          {percent}
          <span className="text-[40px] tracking-normal">%</span>
        </span>
        <span className="mov-eyebrow-sm text-mov-muted">{t("movies.match")}</span>
        <span className="sr-only">{t("movies.matchRing.label", { percent: String(match.percent) })}</span>
      </div>
    </article>
  );
}

function MatchNumber({ percent, final }: { percent: number; final: number }) {
  return (
    <div className="mov-num text-[60px] leading-none tracking-[-0.03em] text-mov-accent">
      <span aria-hidden="true">
        {percent}
        <span className="text-[28px] tracking-normal">%</span>
      </span>
      <span className="sr-only">{t("movies.matchRing.label", { percent: String(final) })}</span>
    </div>
  );
}
