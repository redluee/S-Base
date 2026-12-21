import type { EntryData, HabitData, HabitKind, NotesItem, NotesItemOf } from "@backend/shared/notes";
import { openToTryItems } from "./action-helpers";
import { dayKey, isVisible } from "./timeline-helpers";

type Entry = NotesItemOf<"entry">;
type Habit = NotesItemOf<"habit">;
type Checkin = NotesItemOf<"checkin">;
type ListItem = NotesItemOf<"listItem">;

export function todayEntries(items: Iterable<NotesItem>, now: number): Entry[] {
  const today = dayKey(now);
  const entries: Entry[] = [];
  for (const item of items) if (item.type === "entry" && isVisible(item) && dayKey(item.createdAt) === today) entries.push(item);
  return entries.sort((a, b) => a.createdAt - b.createdAt || a.id.localeCompare(b.id));
}

export function dayHabits(items: Iterable<NotesItem>): Habit[] {
  const habits: Habit[] = [];
  for (const item of items) if (item.type === "habit" && isVisible(item)) habits.push(item);
  return habits.sort((a, b) => a.createdAt - b.createdAt || a.id.localeCompare(b.id));
}

export function checkinFor(items: Iterable<NotesItem>, habitId: string, date: string): Checkin | null {
  for (const item of items)
    if (item.type === "checkin" && isVisible(item) && item.data.habitId === habitId && item.data.date === date) return item;
  return null;
}

export function habitData(name: string, kind: HabitKind, unit: string): HabitData {
  return { name: name.trim(), kind, unit: kind === "number" ? unit.trim() : "", dailyTarget: null };
}

export function journalData(text: string): EntryData {
  return { text: text.trim(), attachments: [], home: null, topics: [], pinned: false, journal: true };
}

export function parseHabitValue(raw: string): number | null {
  const value = Number(raw.trim().replace(",", "."));
  return raw.trim() !== "" && Number.isFinite(value) && value >= 0 ? value : null;
}

function hash(text: string): number {
  let h = 2166136261;
  for (let i = 0; i < text.length; i += 1) {
    h ^= text.charCodeAt(i);
    h = Math.imul(h, 16777619);
  }
  return h >>> 0;
}

export function dailyToTry(items: Iterable<NotesItem>, now: number, count = 2): ListItem[] {
  const day = dayKey(now);
  return openToTryItems(items)
    .map((item) => ({ item, rank: hash(`${day}:${item.id}`) }))
    .sort((a, b) => a.rank - b.rank || a.item.id.localeCompare(b.item.id))
    .slice(0, count)
    .map((r) => r.item);
}
