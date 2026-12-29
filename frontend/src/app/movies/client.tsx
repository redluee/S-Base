"use client";

import { Suspense, useCallback, useEffect, useState, type CSSProperties, type MouseEvent } from "react";
import { useSearchParams } from "next/navigation";
import type { MovieStatus, MovieSummary } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { movieTabDirection, movieTabHref, parseMovieTab, type MovieTab } from "./movie-tabs";
import { clearScroll, loadSavedScreen, loadedByBack, markScroll, pendingScroll } from "./screen-memory";
import type { MoviesScreenProps } from "./screen-types";
import { BottomNav, Sidebar } from "./nav";
import { Favorieten } from "./favourites";
import { LogSheet, type LogIntent } from "./log-sheet";
import { Action, Notice, panel, cx } from "./ui";
import { VoorJou } from "./voor-jou";
import { Watchlist } from "./watchlist";
import { Gezien } from "./gezien";

const emptyCounts = { watched: 0, watchlist: 0, hidden: 0, favourites: 0 };

export function MoviesClient({ initialStatus }: { initialStatus: MovieStatus | null }) {
  return (
    <Suspense fallback={null}>
      <MoviesShell initialStatus={initialStatus} />
    </Suspense>
  );
}

function MoviesShell({ initialStatus }: { initialStatus: MovieStatus | null }) {
  const searchParams = useSearchParams();
  const tab = parseMovieTab(searchParams.get("tab"));
  const [shownTab, setShownTab] = useState(tab);
  const [direction, setDirection] = useState<1 | -1>(1);
  if (tab !== shownTab) {
    setDirection(movieTabDirection(shownTab, tab));
    setShownTab(tab);
  }
  const goTo = useCallback((value: MovieTab) => {
    window.history.pushState(null, "", movieTabHref(value));
    window.scrollTo({ top: 0 });
  }, []);

  const [status, setStatus] = useState<MovieStatus | null>(initialStatus);
  const [error, setError] = useState("");
  const [revision, setRevision] = useState(0);
  const [log, setLog] = useState<{ open: boolean; movie: MovieSummary | null; intent: LogIntent }>({
    open: false,
    movie: null,
    intent: "log",
  });

  const refreshStatus = useCallback(async () => {
    try {
      setStatus(await moviesApi.status());
      setError("");
    } catch (err) {
      setError(apiErrorMessage(err, "movies.failed"));
    }
  }, []);

  // `initialStatus` only paints the first frame: after Back, Next reuses the cached payload, so counts may be stale.
  useEffect(() => {
    void Promise.resolve().then(refreshStatus);
  }, [refreshStatus]);

  const onChanged = useCallback(() => {
    setRevision((value) => value + 1);
    void refreshStatus();
  }, [refreshStatus]);
  const openLog = useCallback((movie: MovieSummary | null = null) => setLog({ open: true, movie, intent: "log" }), []);
  const openSearch = useCallback(() => setLog({ open: true, movie: null, intent: "search" }), []);
  const closeLog = useCallback(() => setLog((value) => ({ ...value, open: false })), []);

  // The server does not know the saved lists, so after a page load the screen is made again once they are read.
  const [restored, setRestored] = useState(false);
  useEffect(() => {
    if (loadedByBack() && loadSavedScreen()) void Promise.resolve().then(() => setRestored(true));
  }, []);

  useRestoreScroll(tab, Boolean(status?.catalog), restored);
  const rememberScroll = (event: MouseEvent) => {
    if (event.target instanceof Element && event.target.closest('a[href^="/movies/movie/"]')) markScroll(tab, window.scrollY);
  };

  const counts = status?.counts ?? emptyCounts;
  return (
    <div className="flex gap-6" onClickCapture={rememberScroll}>
      <Sidebar current={tab} counts={counts} onSelect={goTo} onLog={() => openLog()} onSearch={openSearch} />
      <main className="flex min-w-0 max-w-[1120px] flex-1 flex-col gap-6">
        {error && (
          <Notice error>
            {error}{" "}
            <button type="button" onClick={() => void refreshStatus()} className="mov-focus cursor-pointer font-semibold underline">
              {t("movies.retry")}
            </button>
          </Notice>
        )}
        {!status ? (
          !error && <p className="text-mov-body text-mov-muted">{t("movies.loading")}</p>
        ) : !status.catalog ? (
          <CatalogMissing onRetry={() => void refreshStatus()} />
        ) : (
          <div key={`${tab}-${restored}`} style={{ "--mov-dir": direction } as CSSProperties} className="animate-mov-screen">
            <Screen tab={tab} props={{ status, revision, onChanged, openLog, openSearch, goTo }} />
          </div>
        )}
      </main>
      <BottomNav current={tab} onSelect={goTo} />
      <LogSheet
        open={log.open}
        onClose={closeLog}
        movie={log.movie}
        intent={log.intent}
        onLogged={onChanged}
        onChanged={onChanged}
      />
    </div>
  );
}

/**
 * After Back from a detail page, scrolls to where the list was. Screens paint their remembered data on the first frame,
 * but images and late pages can still grow the page, so it retries for a moment and gives up as soon as the user scrolls.
 */
function useRestoreScroll(tab: MovieTab, ready: boolean, restored: boolean) {
  useEffect(() => {
    if (!ready) return;
    const target = pendingScroll(tab);
    if (target === null) return;
    let frame = 0;
    let tries = 0;
    const detach = () => {
      cancelAnimationFrame(frame);
      window.removeEventListener("wheel", stop);
      window.removeEventListener("touchstart", stop);
      window.removeEventListener("keydown", stop);
    };
    const stop = () => {
      detach();
      clearScroll();
    };
    const step = () => {
      window.scrollTo({ top: target });
      if (Math.abs(window.scrollY - target) < 2 && tries > 10) return stop();
      if (++tries < 90) frame = requestAnimationFrame(step);
      else stop();
    };
    window.addEventListener("wheel", stop, { passive: true });
    window.addEventListener("touchstart", stop, { passive: true });
    window.addEventListener("keydown", stop);
    frame = requestAnimationFrame(step);
    return detach;
  }, [tab, ready, restored]);
}

function Screen({ tab, props }: { tab: MovieTab; props: MoviesScreenProps }) {
  if (tab === "watchlist") return <Watchlist {...props} />;
  if (tab === "gezien") return <Gezien {...props} />;
  if (tab === "favorieten") return <Favorieten {...props} />;
  return <VoorJou {...props} />;
}

function CatalogMissing({ onRetry }: { onRetry: () => void }) {
  return (
    <section className={cx(panel, "relative flex flex-col gap-4 overflow-hidden p-6")}>
      <div aria-hidden="true" className="absolute -top-24 -right-24 size-64 rounded-full bg-mov-accent opacity-10" />
      <h1 className="relative font-mov-display text-mov-amount text-mov-strong">{t("movies.catalogMissing.title")}</h1>
      <p className="relative max-w-[520px] text-mov-body text-mov-subtle">{t("movies.catalogMissing.body")}</p>
      <Action variant="secondary" onClick={onRetry} className="relative self-start">
        {t("movies.retry")}
      </Action>
    </section>
  );
}
