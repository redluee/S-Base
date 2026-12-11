"use client";

import { useEffect, useRef, useState } from "react";
import type { MovieEntryState, MovieSearchResult, MovieSummary } from "@backend/types/movies";
import { t } from "@/lib/lang";
import { LogForm } from "./log-form";
import { MovieSearch, type SearchRowUpdates } from "./movie-search";
import { Sheet } from "./sheet";
import { Toast, useToast } from "./toast";

export type LogStep = "search" | "form";
/** Which entry point opened the sheet: only the title differs ("Zoeken" or "Gezien loggen"). */
export type LogIntent = "search" | "log";

export interface LogSheetProps {
  open: boolean;
  onClose: () => void;
  /** Preselected movie: the sheet opens on the form step. Without one it starts with search. */
  movie?: MovieSummary | null;
  /** Whether the preselected movie is already a favourite. */
  favourite?: boolean;
  intent?: LogIntent;
  /**
   * Called with the new entry state after a watch was saved; a toast follows. A preselected movie closes the sheet, a
   * movie picked from search returns to the results, which then show it as watched.
   */
  onLogged: (state: MovieEntryState, movie: MovieSummary) => void;
  /** Called after a watchlist change from the search results. */
  onChanged?: () => void;
}

/** Search sheet: results with Watchlist / Gezien, "Gezien" shows the log form in place; saving returns to the results with a toast. */
export function LogSheet({ open, onClose, movie = null, favourite = false, intent = "log", onLogged, onChanged }: LogSheetProps) {
  const [picked, setPicked] = useState<MovieSearchResult | null>(null);
  const [updates, setUpdates] = useState<SearchRowUpdates>({});
  const [round, setRound] = useState(0);
  const [wasOpen, setWasOpen] = useState(open);
  const whenRef = useRef<HTMLDivElement>(null);
  const searchRef = useRef<HTMLDivElement>(null);
  const searchScroll = useRef(0);
  const returnTo = useRef<string | null>(null);
  const { toast, show } = useToast();
  // Reset on open, not on close, so the closing sheet keeps showing the step it was on.
  if (open !== wasOpen) {
    setWasOpen(open);
    if (open) {
      setPicked(null);
      setUpdates({});
      setRound((value) => value + 1);
    }
  }
  const current = movie ?? picked;
  const step: LogStep = current ? "form" : "search";
  const title = step === "search" && intent === "search" ? t("movies.search.title") : t("movies.log.title");

  // Back on the results after the form: the same scroll position, focus on the movie's row instead of the search field
  // (runs after the sheet's own focus effect, so no keyboard pops up on mobile).
  useEffect(() => {
    const tconst = returnTo.current;
    const root = searchRef.current;
    if (step !== "search" || tconst === null || !root) return;
    returnTo.current = null;
    if (root.parentElement) root.parentElement.scrollTop = searchScroll.current;
    root.querySelector<HTMLElement>(`[data-tconst="${CSS.escape(tconst)}"] > button:last-child`)?.focus({ preventScroll: true });
  }, [step]);

  function pick(target: MovieSearchResult) {
    searchScroll.current = searchRef.current?.parentElement?.scrollTop ?? 0;
    setPicked(target);
  }

  function backToResults(tconst: string) {
    returnTo.current = tconst;
    setPicked(null);
  }

  function saved(state: MovieEntryState, target: MovieSummary) {
    onLogged(state, target);
    if (movie) onClose();
    else {
      setUpdates((value) => ({
        ...value,
        [target.tconst]: { watched: true, onWatchlist: state.onWatchlist, favourite: state.favourite },
      }));
      backToResults(target.tconst);
    }
    show(t(state.favourite ? "movies.log.toastFavourite" : "movies.log.toast", { title: target.title }));
  }

  return (
    <>
      <Sheet
        open={open}
        onClose={onClose}
        title={title}
        initialFocus={step === "form" ? whenRef : undefined}
        focusKey={`${step}-${round}`}
      >
        {!movie && (
          <div ref={searchRef} hidden={step === "form"}>
            <MovieSearch key={round} updates={updates} onLog={pick} onChanged={onChanged} />
          </div>
        )}
        {current && (
          <LogForm
            key={`${current.tconst}-${round}`}
            movie={current}
            initialFavourite={movie ? favourite : (picked?.favourite ?? false)}
            whenRef={whenRef}
            onBack={movie ? undefined : () => backToResults(current.tconst)}
            onSaved={(state) => saved(state, current)}
          />
        )}
      </Sheet>
      <Toast toast={toast} />
    </>
  );
}
