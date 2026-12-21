"use client";

import { useMemo, useState } from "react";
import { t } from "@/lib/lang";
import { EntryActions, EntryBody } from "./entry-row";
import { dailyToTry, journalData, todayEntries } from "./day-helpers";
import { HabitStrip } from "./habit-strip";
import { nowMs } from "./action-helpers";
import { useStore } from "./store-context";
import { amsterdamDay } from "./habit-stats";
import { SectionTitle, type ToastState } from "./ui";

const time = (at: number) => new Date(at).toLocaleTimeString("nl-NL", { hour: "2-digit", minute: "2-digit" });

function Journal({ onToast }: { onToast: (toast: ToastState) => void }) {
  const store = useStore();
  const [text, setText] = useState("");
  const save = () => {
    if (!text.trim()) return;
    store.create({ type: "entry", context: null, subcategory: null, private: true, data: journalData(text) });
    setText("");
    onToast({ message: t("notes.day.journalSaved") });
  };
  return (
    <form
      className="flex flex-col gap-2"
      onSubmit={(e) => {
        e.preventDefault();
        save();
      }}
    >
      <textarea
        value={text}
        onChange={(e) => setText(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) save();
        }}
        rows={3}
        placeholder={t("notes.day.journalPlaceholder")}
        aria-label={t("notes.day.journal")}
        className="w-full rounded-xl border border-border bg-card px-3 py-2 text-sm"
      />
      <button type="submit" className="min-h-11 self-end rounded-lg bg-brand px-5 text-sm font-medium text-black focus-visible:outline-2 focus-visible:outline-brand">
        {t("notes.day.journalSave")}
      </button>
    </form>
  );
}

export function DayView({ onToast, onConflict }: { onToast: (toast: ToastState) => void; onConflict: (id: string) => void }) {
  const store = useStore();
  const now = nowMs();
  const today = amsterdamDay(now);
  const entries = useMemo(() => todayEntries(store.items.values(), nowMs()), [store.items]);
  const picks = useMemo(() => dailyToTry(store.items.values(), nowMs()), [store.items]);

  return (
    <section className="flex flex-col gap-6">
      <h2 className="font-display text-xl first-letter:uppercase">
        {new Date().toLocaleDateString("nl-NL", { weekday: "long", day: "numeric", month: "long" })}
      </h2>
      <div>
        <SectionTitle>{t("notes.day.habits")}</SectionTitle>
        <HabitStrip date={today} />
      </div>
      <div>
        <SectionTitle>{t("notes.day.journal")}</SectionTitle>
        <Journal onToast={onToast} />
      </div>
      <div>
        <SectionTitle>{t("notes.day.entries")}</SectionTitle>
        {entries.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.day.noEntries")}</p> : null}
        <div className="flex flex-col gap-2">
          {entries.map((entry) => (
            <article key={entry.id} className="flex items-start gap-2 rounded-xl bg-card p-3">
              <div className="min-w-0 flex-1">
                <EntryBody entry={entry} />
                <p className="mt-1 text-xs text-muted-foreground tabular-nums">{time(entry.createdAt)}</p>
              </div>
              <EntryActions entry={entry} onToast={onToast} onConflict={onConflict} />
            </article>
          ))}
        </div>
      </div>
      <div>
        <SectionTitle>{t("notes.day.toTry")}</SectionTitle>
        {picks.length === 0 ? <p className="text-sm text-muted-foreground">{t("notes.day.noToTry")}</p> : null}
        <ul className="flex flex-col gap-2">
          {picks.map((item) => (
            <li key={item.id} className="min-h-11 rounded-xl bg-card px-3 py-3 text-sm">
              {item.data.text}
            </li>
          ))}
        </ul>
      </div>
    </section>
  );
}
