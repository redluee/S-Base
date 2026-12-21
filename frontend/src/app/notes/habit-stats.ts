import type { NotesItem, NotesItemOf } from "@backend/shared/notes";
import { isVisible } from "./timeline-helpers";

type Habit = NotesItemOf<"habit">;

export const STATS_DAYS = 30;
const DAY_MS = 86_400_000;
const ZONE = "Europe/Amsterdam";

const formatter = new Intl.DateTimeFormat("en-CA", { timeZone: ZONE, year: "numeric", month: "2-digit", day: "2-digit" });

export function amsterdamDay(at: number): string {
  return formatter.format(new Date(at));
}

const dayNumber = (date: string): number => Date.parse(`${date}T00:00:00Z`) / DAY_MS;
const fromNumber = (n: number): string => new Date(n * DAY_MS).toISOString().slice(0, 10);

export function shiftDay(date: string, delta: number): string {
  return fromNumber(dayNumber(date) + delta);
}

export interface StatsDay {
  date: string;
  value: number;
  done: boolean;
  beforeStart: boolean;
}

export interface HabitStats {
  days: StatsDay[];
  currentStreak: number;
  longestStreak: number;
  completed: number;
  tracked: number;
  rate: number;
  total: number;
  average: number | null;
  loggedDays: number;
}

function valuesByDate(items: Iterable<NotesItem>, habitId: string): Map<string, number> {
  const byDate = new Map<string, number>();
  for (const item of items) {
    if (item.type !== "checkin" || !isVisible(item) || item.data.habitId !== habitId) continue;
    byDate.set(item.data.date, (byDate.get(item.data.date) ?? 0) + item.data.value);
  }
  return byDate;
}

export function isDone(habit: Habit, value: number | undefined): boolean {
  if (value === undefined) return false;
  if (habit.data.kind === "yesNo") return true;
  const target = habit.data.dailyTarget;
  return target !== null && target > 0 ? value >= target : value > 0;
}

function streaks(habit: Habit, byDate: Map<string, number>, today: string): { current: number; longest: number } {
  const done = [...byDate.entries()].filter(([date, v]) => date <= today && isDone(habit, v)).map(([date]) => dayNumber(date)).sort((a, b) => a - b);
  let longest = 0;
  let run = 0;
  let previous = Number.NaN;
  for (const n of done) {
    run = n === previous + 1 ? run + 1 : 1;
    longest = Math.max(longest, run);
    previous = n;
  }
  let current = 0;
  const todayN = dayNumber(today);
  let cursor = isDone(habit, byDate.get(today)) ? todayN : todayN - 1;
  while (isDone(habit, byDate.get(fromNumber(cursor)))) {
    current += 1;
    cursor -= 1;
  }
  return { current, longest };
}

export function habitStats(habit: Habit, items: Iterable<NotesItem>, now: number): HabitStats {
  const today = amsterdamDay(now);
  const byDate = valuesByDate(items, habit.id);
  const earliest = [...byDate.keys()].reduce((a, b) => (a < b ? a : b), amsterdamDay(habit.createdAt));
  const start = [amsterdamDay(habit.createdAt), earliest].reduce((a, b) => (a < b ? a : b));
  const days: StatsDay[] = [];
  for (let i = STATS_DAYS - 1; i >= 0; i -= 1) {
    const date = shiftDay(today, -i);
    const value = byDate.get(date) ?? 0;
    days.push({ date, value, done: isDone(habit, byDate.get(date)), beforeStart: date < start });
  }
  const tracked = days.filter((d) => !d.beforeStart).length;
  const completed = days.filter((d) => d.done).length;
  const logged = days.filter((d) => byDate.has(d.date) && d.value > 0);
  const total = days.reduce((sum, d) => sum + d.value, 0);
  const { current, longest } = streaks(habit, byDate, today);
  return {
    days,
    currentStreak: current,
    longestStreak: longest,
    completed,
    tracked,
    rate: tracked === 0 ? 0 : Math.round((completed / tracked) * 100),
    total,
    average: habit.data.kind === "number" && logged.length > 0 ? total / logged.length : null,
    loggedDays: logged.length,
  };
}

export function formatNumber(value: number): string {
  return value.toLocaleString("nl-NL", { maximumFractionDigits: 1 });
}
