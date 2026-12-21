import {
  type InheritSource,
  type NotesContext,
  type NotesItem,
  type NotesItemOf,
  inheritFrom,
  isStaleProject,
} from "@backend/shared/notes";
import { isVisible } from "./timeline-helpers";

type Entry = NotesItemOf<"entry">;
type Task = NotesItemOf<"task">;
type Project = NotesItemOf<"project">;

export interface PickUp {
  next: Task | null;
  lastEntry: Entry | null;
  openTasks: number;
  openQuestions: number;
  pinned: Entry[];
}

export interface NextView {
  topTasks: { project: Project; task: Task }[];
  stale: Project[];
  meeting: NotesItemOf<"meeting"> | null;
  toTry: NotesItemOf<"listItem">[];
}

export function comparePosition(a: Task, b: Task): number {
  return a.data.position < b.data.position ? -1 : a.data.position > b.data.position ? 1 : 0;
}

export function appendPosition(tasks: Task[]): string {
  const last = tasks.map((t) => t.data.position).sort().at(-1);
  return last ? `${last}m` : "m";
}

export function projectEntries(items: Iterable<NotesItem>, projectId: string): Entry[] {
  const entries: Entry[] = [];
  for (const item of items) {
    if (item.type === "entry" && isVisible(item) && item.data.home?.type === "project" && item.data.home.id === projectId)
      entries.push(item);
  }
  return entries.sort((a, b) => a.createdAt - b.createdAt);
}

export function projectTasks(items: Iterable<NotesItem>, projectId: string): Task[] {
  const tasks: Task[] = [];
  for (const item of items) if (item.type === "task" && isVisible(item) && item.data.projectId === projectId) tasks.push(item);
  return tasks.sort(comparePosition);
}

export function openTasks(tasks: Task[]): Task[] {
  return tasks.filter((t) => t.data.doneAt === null);
}

export function pickUp(items: ReadonlyMap<string, NotesItem>, projectId: string): PickUp {
  const all = [...items.values()];
  const entries = projectEntries(all, projectId);
  const open = openTasks(projectTasks(all, projectId));
  const openQuestions = all.filter(
    (i) => i.type === "question" && isVisible(i) && i.data.projectId === projectId && i.data.state === "open",
  ).length;
  return {
    next: open[0] ?? null,
    lastEntry: entries.at(-1) ?? null,
    openTasks: open.length,
    openQuestions,
    pinned: entries.filter((e) => e.data.pinned),
  };
}

export function lastActivity(items: Iterable<NotesItem>, project: Project): number {
  let latest = project.updatedAt;
  for (const item of items) {
    const linked =
      (item.type === "entry" && item.data.home?.type === "project" && item.data.home.id === project.id) ||
      ((item.type === "task" || item.type === "question" || item.type === "meeting") &&
        item.data.projectId === project.id);
    if (linked) latest = Math.max(latest, item.updatedAt);
  }
  return latest;
}

export function nextView(items: ReadonlyMap<string, NotesItem>, context: NotesContext | null, now = Date.now()): NextView {
  const all = [...items.values()].filter(isVisible);
  const inContext = (i: NotesItem) => context === null || i.context === context;
  const projects = all
    .filter((i): i is Project => i.type === "project" && i.data.status === "active" && inContext(i))
    .sort((a, b) => a.data.name.localeCompare(b.data.name));
  const topTasks = projects.flatMap((project) => {
    const task = openTasks(projectTasks(all, project.id))[0];
    return task ? [{ project, task }] : [];
  });
  const stale = projects.filter((p) => isStaleProject(lastActivity(all, p), now));
  const meeting =
    all
      .filter((i): i is NotesItemOf<"meeting"> => i.type === "meeting" && inContext(i) && i.data.startsAt !== null)
      .filter((m) => Date.parse(m.data.startsAt ?? "") >= now)
      .sort((a, b) => Date.parse(a.data.startsAt ?? "") - Date.parse(b.data.startsAt ?? ""))[0] ?? null;
  const toTryLists = new Set(all.filter((i) => i.type === "list" && i.data.kind === "toTry").map((l) => l.id));
  const toTry = all
    .filter(
      (i): i is NotesItemOf<"listItem"> =>
        i.type === "listItem" && toTryLists.has(i.data.listId) && i.data.doneAt === null && inContext(i),
    )
    .slice(0, 2);
  return { topTasks, stale, meeting, toTry };
}

export function captureInherit(
  home: NotesItem | null,
  chosen: NotesContext | null,
  fallback: NotesContext | null,
): InheritSource {
  return inheritFrom(home, { context: chosen ?? fallback, subcategory: null, private: false });
}

export function foldOlder(entries: Entry[], now = Date.now()): { entry: Entry; folded: boolean }[] {
  const weekAgo = now - 7 * 86_400_000;
  return entries.map((entry) => ({ entry, folded: entry.createdAt < weekAgo }));
}

export function sinceVisitIndex(entries: Entry[], lastVisit: number | null): number {
  if (lastVisit === null) return -1;
  return entries.findIndex((e) => e.createdAt > lastVisit);
}

export function agoParts(at: number, now = Date.now()): { key: string; n: number } {
  const minutes = Math.floor((now - at) / 60_000);
  if (minutes < 1) return { key: "notes.ago.now", n: 0 };
  if (minutes < 60) return { key: "notes.ago.minutes", n: minutes };
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return { key: "notes.ago.hours", n: hours };
  return { key: "notes.ago.days", n: Math.floor(hours / 24) };
}
