"use client";

import Link from "next/link";
import type { CSSProperties } from "react";
import { RECOMMENDATION_LIMIT } from "@backend/shared/movies";
import type { Recommendation } from "@backend/types/movies";
import { t } from "@/lib/lang";
import { staggerIndex } from "./infinite-list";
import { MovieArt } from "./movie-art";
import { recMeta } from "./rec-meta";
import { SaveButton, recHref } from "./rec-shared";
import { cx } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";

export interface RecListProps {
  items: Recommendation[];
  saved: (tconst: string) => boolean;
  busy: (tconst: string) => boolean;
  onToggleSave: (item: Recommendation) => void;
  dimmed?: boolean;
}

const stagger = (index: number) =>
  ({ animationDelay: `${staggerIndex(index, RECOMMENDATION_LIMIT) * 60}ms` }) as CSSProperties;

/** "Meer voor jou": rows on mobile, a grid of image cards with a save button from 1024px. */
export function VoorJouList({ items, saved, busy, onToggleSave, dimmed = false }: RecListProps) {
  return (
    <div className={cx("transition-opacity duration-200", dimmed && "opacity-50")} aria-busy={dimmed}>
      <ul className="flex flex-col gap-3 lg:hidden">
        {items.map((item, index) => (
          <li key={item.movie.tconst} style={stagger(index)} className="animate-mov-row">
            <RecRow item={item} />
          </li>
        ))}
      </ul>
      <ul className="hidden grid-cols-[repeat(auto-fill,minmax(200px,1fr))] gap-4 lg:grid">
        {items.map((item, index) => (
          <li key={item.movie.tconst} style={stagger(index)} className="animate-mov-rise">
            <RecCard
              item={item}
              saved={saved(item.movie.tconst)}
              busy={busy(item.movie.tconst)}
              onToggle={() => onToggleSave(item)}
            />
          </li>
        ))}
      </ul>
    </div>
  );
}

function RecRow({ item }: { item: Recommendation }) {
  const { movie, match } = item;
  const press = usePress();
  return (
    <Link
      href={recHref(movie.tconst)}
      {...mergePress(press, {})}
      className="mov-press mov-focus flex items-center gap-3.5 rounded-mov-card bg-mov-surface py-3 pr-4 pl-3"
    >
      <MovieArt movie={movie} className="h-[84px] w-[60px] rounded-xl" />
      <span className="flex min-w-0 flex-1 flex-col gap-[5px]">
        <span className="text-mov-body leading-tight font-semibold text-mov-fg">{movie.title}</span>
        <span className="text-xs text-mov-muted">{recMeta(movie, false)}</span>
      </span>
      <span className="flex shrink-0 flex-col items-end gap-1">
        <span className="mov-num text-mov-stat text-mov-fg">{match.percent}%</span>
        <span className="text-[10px] leading-none font-semibold tracking-[0.12em] text-mov-muted uppercase">
          {t("movies.match")}
        </span>
      </span>
    </Link>
  );
}

function RecCard({
  item,
  saved,
  busy,
  onToggle,
}: {
  item: Recommendation;
  saved: boolean;
  busy: boolean;
  onToggle: () => void;
}) {
  const { movie, match } = item;
  return (
    <div className="flex h-full flex-col gap-3 rounded-mov-card bg-mov-surface p-3 transition-transform duration-500 ease-mov-bounce hover:-translate-y-1.5">
      <Link
        href={recHref(movie.tconst)}
        aria-label={`${movie.title}, ${t("movies.matchRing.label", { percent: String(match.percent) })}`}
        className="mov-focus relative block overflow-hidden rounded-mov-tile"
      >
        <MovieArt movie={movie} className="aspect-[3/4] w-full" />
        <span data-theme="dark" className="mov-num absolute bottom-2.5 left-2.5 flex h-7 items-center rounded-full bg-mov-art-chip px-2.5 text-[13px] text-mov-strong">
          {match.percent}%
        </span>
      </Link>
      <div className="flex items-start gap-2 px-1 pb-1">
        <div className="flex min-w-0 flex-1 flex-col gap-[5px]">
          <span className="text-mov-body leading-tight font-semibold text-mov-fg">{movie.title}</span>
          <span className="text-xs text-mov-muted">{recMeta(movie, false)}</span>
        </div>
        <SaveButton title={movie.title} saved={saved} busy={busy} onToggle={onToggle} />
      </div>
    </div>
  );
}
