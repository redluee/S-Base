"use client";

import { useRef, useState } from "react";
import type { MovieEntryState, MovieSearchResult, MovieSummary } from "@backend/types/movies";
import { t } from "@/lib/lang";
import { LogForm } from "./log-form";
import { MovieSearch } from "./movie-search";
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
  /** Called with the new entry state after a watch was saved; the sheet then closes and shows a toast. */
  onLogged: (state: MovieEntryState, movie: MovieSummary) => void;
  /** Called after a watchlist change from the search results. */
  onChanged?: () => void;
}

/** Search sheet: results with Watchlist / Gezien, "Gezien" shows the log form in place; saving closes with a toast. */
export function LogSheet({ open, onClose, movie = null, favourite = false, intent = "log", onLogged, onChanged }: LogSheetProps) {
  const [picked, setPicked] = useState<MovieSearchResult | null>(null);
  const [round, setRound] = useState(0);
  const [wasOpen, setWasOpen] = useState(open);
  const whenRef = useRef<HTMLDivElement>(null);
  const { toast, show } = useToast();
  // Reset on open, not on close, so the closing sheet keeps showing the step it was on.
  if (open !== wasOpen) {
    setWasOpen(open);
    if (open) {
      setPicked(null);
      setRound((value) => value + 1);
    }
  }
  const current = movie ?? picked;
  const step: LogStep = current ? "form" : "search";
  const title = step === "search" && intent === "search" ? t("movies.search.title") : t("movies.log.title");

  function saved(state: MovieEntryState, target: MovieSummary) {
    onLogged(state, target);
    onClose();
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
          <div hidden={step === "form"}>
            <MovieSearch key={round} onLog={setPicked} onChanged={onChanged} />
          </div>
        )}
        {current && (
          <LogForm
            key={`${current.tconst}-${round}`}
            movie={current}
            initialFavourite={movie ? favourite : (picked?.favourite ?? false)}
            whenRef={whenRef}
            onBack={movie ? undefined : () => setPicked(null)}
            onSaved={(state) => saved(state, current)}
          />
        )}
      </Sheet>
      <Toast toast={toast} />
    </>
  );
}
