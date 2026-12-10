"use client";

import type { MovieMatch } from "@backend/types/movies";
import { t } from "@/lib/lang";
import { MatchRing } from "./match-ring";

/** Match card on the detail page: the ring with the percentage and "Match voor jou". */
export function DetailMatch({ match }: { match: MovieMatch }) {
  return (
    <section className="animate-mov-rise relative flex items-center gap-4 overflow-hidden rounded-mov-card bg-mov-surface p-5 [animation-delay:60ms]">
      <div aria-hidden="true" className="absolute -top-[70px] -right-[60px] size-[180px] rounded-full bg-mov-accent opacity-5" />
      <MatchRing percent={match.percent} size="lg" />
      <span className="relative mov-eyebrow-sm text-mov-muted">{t("movies.detail.matchFor")}</span>
    </section>
  );
}
