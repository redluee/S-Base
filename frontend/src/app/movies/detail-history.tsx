"use client";

import { useState } from "react";
import { Pencil } from "lucide-react";
import { today } from "@backend/shared/dates";
import { isValidWatchDate, MOVIE_MIN_WATCH_YEAR, MOVIE_NOTE_MAX } from "@backend/shared/movies";
import type { MovieEntryState, MovieWatch } from "@backend/types/movies";
import { apiErrorMessage } from "@/lib/api/core";
import { moviesApi } from "@/lib/api/movies";
import { t } from "@/lib/lang";
import { formatWatchDate, historyOrder } from "./detail-format";
import { Sheet } from "./sheet";
import { Action, Notice, cx, fieldLabelClass, inputClass } from "./ui";

/** Watch history on the detail page: newest first, each watch editable (date, note) and deletable in a sheet. */
export function DetailHistory({
  watches,
  onChanged,
}: {
  watches: MovieWatch[];
  onChanged: (entry: MovieEntryState | null) => void;
}) {
  const [editing, setEditing] = useState<MovieWatch | null>(null);
  const [open, setOpen] = useState(false);
  const [session, setSession] = useState(0);
  const items = historyOrder(watches);
  return (
    <section className="flex flex-col gap-3">
      <div className="flex items-baseline justify-between gap-3">
        <h2 className="mov-eyebrow-sm text-mov-muted">{t("movies.detail.history")}</h2>
        <span className="text-mov-meta text-mov-muted">{t("movies.detail.historyCount", { count: String(watches.length) })}</span>
      </div>
      <ul className="flex flex-col overflow-hidden rounded-mov-card bg-mov-surface">
        {items.map((watch) => {
          const date = formatWatchDate(watch.watchedOn) ?? t("movies.detail.unknownDate");
          return (
            <li key={watch.id} className="flex items-center gap-3 border-b border-mov-divider py-2 pr-2 pl-5 last:border-b-0">
              <div className="flex min-w-0 flex-1 flex-col gap-0.5 py-1.5">
                <span className="text-mov-body font-semibold text-mov-fg">{date}</span>
                <span className="text-mov-meta text-mov-muted">
                  {t(watch.first ? "movies.detail.firstWatch" : "movies.detail.rewatch")}
                </span>
                {watch.note && <p className="mt-1 text-mov-meta break-words whitespace-pre-line text-mov-soft">{watch.note}</p>}
              </div>
              <button
                type="button"
                onClick={() => {
                  setEditing(watch);
                  setSession((value) => value + 1);
                  setOpen(true);
                }}
                aria-label={t("movies.detail.editWatchLabel", { date })}
                className="mov-focus flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full text-mov-muted hover:bg-mov-raised hover:text-mov-fg"
              >
                <Pencil aria-hidden="true" className="size-[18px]" />
              </button>
            </li>
          );
        })}
      </ul>
      <WatchSheet
        key={session}
        watch={editing}
        open={open}
        onClose={() => setOpen(false)}
        onSaved={(entry) => {
          setOpen(false);
          onChanged(entry);
        }}
      />
    </section>
  );
}

function WatchSheet({
  watch,
  open,
  onClose,
  onSaved,
}: {
  watch: MovieWatch | null;
  open: boolean;
  onClose: () => void;
  onSaved: (entry: MovieEntryState | null) => void;
}) {
  const [unknown, setUnknown] = useState(watch?.watchedOn === null);
  const [date, setDate] = useState(watch?.watchedOn ?? today());
  const [note, setNote] = useState(watch?.note ?? "");
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  if (!watch) return null;
  const max = today();
  const dateValid = unknown || isValidWatchDate(date, max);

  const run = async (action: () => Promise<MovieEntryState | null>) => {
    setBusy(true);
    setError("");
    try {
      onSaved(await action());
    } catch (err) {
      setError(apiErrorMessage(err, "movies.failed"));
    } finally {
      setBusy(false);
    }
  };
  const save = () =>
    run(() => moviesApi.updateWatch(watch.id, { watchedOn: unknown ? null : date, note: note.trim() ? note.trim() : null }));
  const remove = () => run(async () => (await moviesApi.removeWatch(watch.id)).entry);

  return (
    <Sheet open={open} onClose={onClose} title={t("movies.detail.editWatch")}>
      <form
        className="flex flex-col gap-5"
        onSubmit={(event) => {
          event.preventDefault();
          if (dateValid && !busy) void save();
        }}
      >
        <label className={fieldLabelClass}>
          {t("movies.detail.date")}
          <input
            type="date"
            value={unknown ? "" : date}
            min={`${MOVIE_MIN_WATCH_YEAR}-01-01`}
            max={max}
            disabled={unknown}
            required={!unknown}
            onChange={(event) => setDate(event.target.value)}
            className={inputClass}
          />
        </label>
        <label className="flex min-h-11 cursor-pointer items-center gap-3 text-mov-body text-mov-fg">
          <input
            type="checkbox"
            checked={unknown}
            onChange={(event) => setUnknown(event.target.checked)}
            className="mov-focus size-5 cursor-pointer accent-mov-accent"
          />
          {t("movies.detail.dateUnknown")}
        </label>
        <label className={fieldLabelClass}>
          {t("movies.detail.note")}
          <textarea
            value={note}
            maxLength={MOVIE_NOTE_MAX}
            rows={3}
            placeholder={t("movies.detail.notePlaceholder")}
            onChange={(event) => setNote(event.target.value)}
            className={cx(inputClass, "h-auto min-h-24 resize-y py-3 leading-normal")}
          />
        </label>
        {error && <Notice error>{error}</Notice>}
        {confirming ? (
          <div className="flex flex-col gap-3 rounded-mov-tile bg-mov-danger-bg p-4">
            <p className="text-sm text-mov-danger-fg">{t("movies.detail.deleteWatchConfirm")}</p>
            <div className="flex gap-2">
              <Action variant="danger" size="sm" disabled={busy} onClick={() => void remove()}>
                {t("movies.detail.deleteWatch")}
              </Action>
              <Action variant="ghost" size="sm" disabled={busy} onClick={() => setConfirming(false)}>
                {t("movies.detail.cancel")}
              </Action>
            </div>
          </div>
        ) : (
          <div className="flex gap-2.5">
            <Action variant="destructive" disabled={busy} onClick={() => setConfirming(true)}>
              {t("movies.detail.deleteWatch")}
            </Action>
            <Action type="submit" variant="primary" disabled={busy || !dateValid} className="flex-1">
              {t("movies.detail.save")}
            </Action>
          </div>
        )}
      </form>
    </Sheet>
  );
}
