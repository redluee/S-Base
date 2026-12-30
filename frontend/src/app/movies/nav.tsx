"use client";

import type { MovieCounts } from "@backend/types/movies";
import { t } from "@/lib/lang";
import { movieTabs, type MovieTab } from "./movie-tabs";
import { Search } from "lucide-react";
import { cx } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";

function TabIcon({ tab, className = "size-[22px]" }: { tab: MovieTab; className?: string }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className={cx("shrink-0", className)}>
      {tab === "voor-jou" && (
        <>
          <circle cx="12" cy="12" r="10" fill="currentColor" opacity=".4" />
          <path d="M10 8l6 4-6 4z" fill="currentColor" />
        </>
      )}
      {tab === "watchlist" && (
        <>
          <rect x="3" y="3" width="18" height="18" rx="5" fill="currentColor" opacity=".4" />
          <path d="M12 7.5v9M7.5 12h9" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" />
        </>
      )}
      {tab === "favorieten" && (
        <>
          <circle cx="12" cy="12" r="10" fill="currentColor" opacity=".4" />
          <path
            d="M12 17.2s-4.6-2.8-4.6-6a2.5 2.5 0 0 1 4.6-1.4 2.5 2.5 0 0 1 4.6 1.4c0 3.2-4.6 6-4.6 6z"
            fill="currentColor"
          />
        </>
      )}
      {tab === "gezien" && (
        <>
          <path d="M12 2.5l10 18H2z" fill="currentColor" opacity=".4" />
          <path d="M8.5 14.5l2.5 2.5 4.5-5" stroke="currentColor" strokeWidth="2.2" fill="none" strokeLinecap="round" strokeLinejoin="round" />
        </>
      )}
    </svg>
  );
}

/** Floating pill navigation from the design (mobile and tablet; hidden from 1024px where the sidebar takes over). */
export function BottomNav({ current, onSelect }: { current: MovieTab; onSelect: (tab: MovieTab) => void }) {
  return (
    <nav
      aria-label={t("movies.navigation")}
      className="pointer-events-none stick-bottom fixed inset-x-0 bottom-[calc(20px+env(safe-area-inset-bottom))] z-40 flex justify-center px-4 lg:hidden"
    >
      <div className="pointer-events-auto flex h-16 w-full max-w-[480px] items-center gap-1 rounded-full bg-mov-raised p-1.5 shadow-mov-nav">
        {movieTabs.map((tab) => (
          <NavItem key={tab} tab={tab} active={tab === current} onSelect={() => onSelect(tab)} layout="pill" />
        ))}
      </div>
    </nav>
  );
}

/** Desktop sidebar (≥ 1024px): tabs with counts, "Zoeken" and the "Film loggen" button. */
export function Sidebar({
  current,
  counts,
  onSelect,
  onLog,
  onSearch,
}: {
  current: MovieTab;
  counts: MovieCounts;
  onSelect: (tab: MovieTab) => void;
  onLog: () => void;
  onSearch: () => void;
}) {
  const press = usePress();
  const searchPress = usePress();
  const countFor: Record<MovieTab, number | null> = {
    "voor-jou": null,
    watchlist: counts.watchlist,
    gezien: counts.watched,
    favorieten: counts.favourites,
  };
  return (
    <nav
      aria-label={t("movies.navigation")}
      className="relative hidden w-[248px] shrink-0 flex-col gap-1.5 self-start overflow-hidden rounded-mov-card bg-mov-surface p-5 lg:sticky lg:top-6 lg:flex"
    >
      <div aria-hidden="true" className="absolute -bottom-[90px] -left-20 size-[200px] rounded-full bg-mov-accent opacity-5" />
      <span className="mov-eyebrow-sm px-3 pt-1 pb-3.5 text-mov-muted">{t("movies.sidebar.heading")}</span>
      {movieTabs.map((tab) => (
        <NavItem key={tab} tab={tab} active={tab === current} onSelect={() => onSelect(tab)} layout="row" count={countFor[tab]} />
      ))}
      <div aria-hidden="true" className="mx-4 mt-2 border-t border-mov-divider" />
      <button
        type="button"
        onClick={onSearch}
        {...mergePress(searchPress, {})}
        className="mov-press mov-focus relative flex h-12 cursor-pointer items-center gap-3 rounded-full px-4 text-sm font-semibold text-mov-muted hover:text-mov-fg"
      >
        <Search className="size-[22px] shrink-0" strokeWidth={2.4} aria-hidden="true" />
        <span className="truncate">{t("movies.nav.search")}</span>
      </button>
      <button
        type="button"
        onClick={onLog}
        {...mergePress(press, {})}
        className="mov-press mov-focus relative mt-4 flex h-12 cursor-pointer items-center justify-center gap-2 rounded-full bg-mov-light text-sm font-semibold text-mov-light-ink"
      >
        <svg viewBox="0 0 24 24" aria-hidden="true" className="size-[18px]">
          <path d="M12 5v14M5 12h14" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" />
        </svg>
        {t("movies.logMovie")}
      </button>
    </nav>
  );
}

function NavItem({
  tab,
  active,
  onSelect,
  layout,
  count = null,
}: {
  tab: MovieTab;
  active: boolean;
  onSelect: () => void;
  layout: "pill" | "row";
  count?: number | null;
}) {
  const press = usePress();
  return (
    <button
      type="button"
      aria-current={active ? "page" : undefined}
      onClick={onSelect}
      {...mergePress(press, {})}
      className={cx(
        "mov-press mov-focus relative flex cursor-pointer items-center rounded-full font-semibold",
        layout === "pill"
          ? "h-[52px] min-w-0 flex-1 flex-col justify-center gap-1 px-1 text-[11px] leading-none"
          : "h-12 gap-3 px-4 text-sm",
        active ? "bg-mov-bg text-mov-accent" : "text-mov-muted hover:text-mov-fg",
      )}
    >
      <TabIcon tab={tab} className={layout === "pill" ? "size-5" : undefined} />
      <span className="max-w-full truncate">{t(`movies.nav.${tab}`)}</span>
      {count !== null && <span className="mov-num ml-auto text-mov-meta">{count}</span>}
    </button>
  );
}
