"use client";

import { useCallback, useState } from "react";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { movieMeta } from "./library-format";
import { useLibraryQuery } from "./library-query";
import { MovieArt } from "./movie-art";
import { Sheet } from "./sheet";
import { Action, EmptyNote, Notice } from "./ui";

/** Verborgen: the dismissed ("Niet interessant") movies with undo. Opened from Gezien. */
export interface VerborgenProps {
  open: boolean;
  onClose: () => void;
  /** Call after an undo so the shell refreshes counts and screens. */
  onChanged: () => void;
}

export function Verborgen({ open, onClose, onChanged }: VerborgenProps) {
  const [opened, setOpened] = useState(0);
  const [wasOpen, setWasOpen] = useState(open);
  if (open !== wasOpen) {
    setWasOpen(open);
    if (open) setOpened((value) => value + 1);
  }
  const load = useCallback(() => moviesApi.hidden(), []);
  const { data, error, setData } = useLibraryQuery(opened > 0 ? load : null, opened);
  const [busy, setBusy] = useState<string | null>(null);
  const [actionError, setActionError] = useState("");

  async function restore(tconst: string) {
    setBusy(tconst);
    setActionError("");
    try {
      await moviesApi.undismiss(tconst);
      setData((current) => current?.filter((movie) => movie.tconst !== tconst) ?? current);
      onChanged();
    } catch (err) {
      setActionError(apiErrorMessage(err, "movies.failed"));
    } finally {
      setBusy(null);
    }
  }

  return (
    <Sheet open={open} onClose={onClose} title={t("movies.verborgen.title")} caption={t("movies.verborgen.caption")}>
      {error && <Notice error>{error}</Notice>}
      {actionError && <Notice error>{actionError}</Notice>}
      {data === null ? (
        !error && <p className="text-mov-body text-mov-muted">{t("movies.loading")}</p>
      ) : data.length === 0 ? (
        <EmptyNote>{t("movies.verborgen.empty")}</EmptyNote>
      ) : (
        <ul className="flex flex-col gap-2.5">
          {data.map((movie) => (
            <li key={movie.tconst} className="flex items-center gap-3 rounded-mov-group bg-mov-raised p-2 pr-2.5">
              <MovieArt movie={movie} className="h-14 w-10 rounded-[10px]" />
              <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                <span className="truncate text-mov-body font-semibold text-mov-fg">{movie.title}</span>
                {movieMeta(movie) && <span className="text-xs text-mov-muted">{movieMeta(movie)}</span>}
              </span>
              <Action
                variant="ghost"
                size="sm"
                disabled={busy === movie.tconst}
                aria-label={t("movies.verborgen.restoreLabel", { title: movie.title })}
                onClick={() => void restore(movie.tconst)}
              >
                {t("movies.verborgen.restore")}
              </Action>
            </li>
          ))}
        </ul>
      )}
    </Sheet>
  );
}
