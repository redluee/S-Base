"use client";

import { BarChart3, Check, Plus } from "lucide-react";
import { useState } from "react";
import { HABIT_KINDS, type HabitKind, type NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { checkinFor, dayHabits, habitData, parseHabitValue } from "./day-helpers";
import { HabitStatsPanel } from "./habit-stats-panel";
import { useStore } from "./store-context";
import { chipClass } from "./ui";

type Habit = NotesItemOf<"habit">;

const field = "min-h-11 rounded-lg border border-border bg-card px-3 text-sm";

function NumberHabit({ habit, date }: { habit: Habit; date: string }) {
  const store = useStore();
  const checkin = checkinFor(store.items.values(), habit.id, date);
  const [open, setOpen] = useState(false);
  const [raw, setRaw] = useState("");
  const unit = habit.data.unit ? ` ${habit.data.unit}` : "";

  const save = () => {
    const value = parseHabitValue(raw);
    if (value === null) return;
    if (checkin) store.update(checkin, { data: { value } });
    else store.create({ type: "checkin", data: { habitId: habit.id, date, value } });
    setOpen(false);
  };

  if (open)
    return (
      <form
        className="flex items-center gap-1"
        onSubmit={(e) => {
          e.preventDefault();
          save();
        }}
      >
        <input
          autoFocus
          inputMode="decimal"
          aria-label={`${habit.data.name}: ${t("notes.day.value")}`}
          value={raw}
          onChange={(e) => setRaw(e.target.value)}
          className={cn(field, "w-24")}
        />
        <button type="submit" aria-label={t("notes.day.habitSave")} className="grid size-11 place-items-center rounded-lg bg-brand text-black focus-visible:outline-2 focus-visible:outline-brand">
          <Check className="size-4" aria-hidden="true" />
        </button>
      </form>
    );
  return (
    <button
      type="button"
      aria-pressed={checkin !== null}
      onClick={() => {
        setRaw(checkin ? String(checkin.data.value) : "");
        setOpen(true);
      }}
      className={chipClass(checkin !== null)}
    >
      {habit.data.name}
      {checkin ? <span className="tabular-nums">{`${checkin.data.value}${unit}`}</span> : null}
    </button>
  );
}

function YesNoHabit({ habit, date }: { habit: Habit; date: string }) {
  const store = useStore();
  const checkin = checkinFor(store.items.values(), habit.id, date);
  return (
    <button
      type="button"
      aria-pressed={checkin !== null}
      onClick={() => {
        if (checkin) store.remove(checkin);
        else store.create({ type: "checkin", data: { habitId: habit.id, date, value: 1 } });
      }}
      className={chipClass(checkin !== null)}
    >
      {checkin ? <Check className="size-4 text-brand" aria-hidden="true" /> : null}
      {habit.data.name}
    </button>
  );
}

function AddHabit({ onDone }: { onDone: () => void }) {
  const store = useStore();
  const [name, setName] = useState("");
  const [kind, setKind] = useState<HabitKind>("yesNo");
  const [unit, setUnit] = useState("");
  return (
    <form
      className="flex flex-wrap items-center gap-2 rounded-xl bg-card p-3"
      onSubmit={(e) => {
        e.preventDefault();
        if (!name.trim()) return;
        store.create({ type: "habit", data: habitData(name, kind, unit) });
        onDone();
      }}
    >
      <input autoFocus className={cn(field, "min-w-0 flex-1")} placeholder={t("notes.day.habitName")} aria-label={t("notes.day.habitName")} value={name} onChange={(e) => setName(e.target.value)} />
      <select className={field} aria-label={t("notes.day.habitKind")} value={kind} onChange={(e) => setKind(e.target.value as HabitKind)}>
        {HABIT_KINDS.map((k) => (
          <option key={k} value={k}>
            {t(k === "yesNo" ? "notes.day.habitKindYesNo" : "notes.day.habitKindNumber")}
          </option>
        ))}
      </select>
      {kind === "number" ? (
        <input className={cn(field, "w-24")} placeholder={t("notes.day.habitUnit")} aria-label={t("notes.day.habitUnit")} value={unit} onChange={(e) => setUnit(e.target.value)} />
      ) : null}
      <button type="submit" className="min-h-11 rounded-lg bg-brand px-4 text-sm font-medium text-black focus-visible:outline-2 focus-visible:outline-brand">
        {t("notes.day.habitSave")}
      </button>
    </form>
  );
}

export function HabitStrip({ date }: { date: string }) {
  const store = useStore();
  const [adding, setAdding] = useState(false);
  const [statsId, setStatsId] = useState<string | null>(null);
  const habits = dayHabits(store.items.values());
  const statsHabit = habits.find((h) => h.id === statsId) ?? null;
  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center gap-2">
        {habits.length === 0 && !adding ? <p className="text-sm text-muted-foreground">{t("notes.day.noHabits")}</p> : null}
        {habits.map((h) => (
          <div key={h.id} className="flex items-center">
            {h.data.kind === "number" ? <NumberHabit habit={h} date={date} /> : <YesNoHabit habit={h} date={date} />}
            <button
              type="button"
              aria-label={t("notes.habitStats.open", { name: h.data.name })}
              aria-expanded={statsId === h.id}
              onClick={() => setStatsId(statsId === h.id ? null : h.id)}
              className="grid size-11 shrink-0 place-items-center rounded-lg text-muted-foreground hover:bg-foreground/[0.06] hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
            >
              <BarChart3 className="size-4" aria-hidden="true" />
            </button>
          </div>
        ))}
        <button type="button" onClick={() => setAdding((v) => !v)} aria-expanded={adding} className={chipClass(false)}>
          <Plus className="size-4" aria-hidden="true" />
          {t("notes.day.addHabit")}
        </button>
      </div>
      {adding ? <AddHabit onDone={() => setAdding(false)} /> : null}
      {statsHabit ? <HabitStatsPanel habit={statsHabit} onClose={() => setStatsId(null)} /> : null}
    </div>
  );
}
