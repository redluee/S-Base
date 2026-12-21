import {
  type Attachment,
  NOTES_CONTEXTS,
  type NotesContext,
  type NotesItem,
  type NotesItemOf,
  isNotesContext,
} from "@backend/shared/notes";

export type TimelineFilter =
  | { kind: "all" }
  | { kind: "context"; context: NotesContext }
  | { kind: "noHome" }
  | { kind: "project"; projectId: string };

export type TimelineItem = NotesItemOf<"entry"> | NotesItemOf<"task"> | NotesItemOf<"meeting">;

export interface TimelineRow {
  item: TimelineItem;
  at: number;
}

export interface TimelineDay {
  day: string;
  rows: TimelineRow[];
}

export const ALL_FILTER: TimelineFilter = { kind: "all" };

export function filterKey(filter: TimelineFilter): string {
  if (filter.kind === "context") return `context:${filter.context}`;
  if (filter.kind === "project") return `project:${filter.projectId}`;
  return filter.kind;
}

export function parseFilterKey(key: string | null): TimelineFilter {
  if (!key) return ALL_FILTER;
  if (key === "noHome") return { kind: "noHome" };
  const [kind, value] = key.split(":");
  if (kind === "context" && isNotesContext(value)) return { kind: "context", context: value };
  if (kind === "project" && value) return { kind: "project", projectId: value };
  return ALL_FILTER;
}

export function isVisible(item: NotesItem): boolean {
  return item.archivedAt === null && item.deletedAt === null;
}

function projectOf(item: TimelineItem): string | null {
  if (item.type === "entry") return item.data.home?.type === "project" ? item.data.home.id : null;
  return item.data.projectId;
}

function hasHome(item: TimelineItem): boolean {
  if (item.type === "entry") return item.data.home !== null;
  return item.data.projectId !== null;
}

export function matchesFilter(item: TimelineItem, filter: TimelineFilter): boolean {
  if (filter.kind === "all") return true;
  if (filter.kind === "context") return item.context === filter.context;
  if (filter.kind === "noHome") return !hasHome(item);
  return projectOf(item) === filter.projectId;
}

export function timelineAt(item: TimelineItem): number | null {
  if (item.type === "task") return item.data.doneAt;
  if (item.type === "meeting") {
    const parsed = item.data.startsAt ? Date.parse(item.data.startsAt) : Number.NaN;
    return Number.isNaN(parsed) ? item.createdAt : parsed;
  }
  return item.createdAt;
}

export function timelineRows(items: Iterable<NotesItem>, filter: TimelineFilter): TimelineRow[] {
  const rows: TimelineRow[] = [];
  for (const item of items) {
    if (item.type !== "entry" && item.type !== "task" && item.type !== "meeting") continue;
    if (!isVisible(item) || !matchesFilter(item, filter)) continue;
    const at = timelineAt(item);
    if (at !== null) rows.push({ item, at });
  }
  return rows.sort((a, b) => a.at - b.at || a.item.id.localeCompare(b.item.id));
}

export function dayKey(at: number): string {
  const d = new Date(at);
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

export function groupByDay(rows: TimelineRow[]): TimelineDay[] {
  const days: TimelineDay[] = [];
  for (const row of rows) {
    const day = dayKey(row.at);
    const last = days.at(-1);
    if (last?.day === day) last.rows.push(row);
    else days.push({ day, rows: [row] });
  }
  return days;
}

export function pinnedProjects(items: Iterable<NotesItem>): NotesItemOf<"project">[] {
  const projects: NotesItemOf<"project">[] = [];
  for (const item of items) if (item.type === "project" && isVisible(item) && item.data.pinnedFilter) projects.push(item);
  return projects.sort((a, b) => a.data.name.localeCompare(b.data.name)).slice(0, 5);
}

export function filterChips(projects: NotesItemOf<"project">[]): TimelineFilter[] {
  return [
    ALL_FILTER,
    ...NOTES_CONTEXTS.map((context) => ({ kind: "context", context }) as const),
    { kind: "noHome" },
    ...projects.map((p) => ({ kind: "project", projectId: p.id }) as const),
  ];
}

export function neighbourFilter(chips: TimelineFilter[], current: TimelineFilter, step: 1 | -1): TimelineFilter {
  const index = chips.findIndex((chip) => filterKey(chip) === filterKey(current));
  const next = Math.min(chips.length - 1, Math.max(0, (index < 0 ? 0 : index) + step));
  return chips[next] ?? current;
}

const URL_PATTERN = /https?:\/\/[^\s<>()]+[^\s<>().,;:!?'"]/g;

export function extractLinks(text: string): Attachment[] {
  const seen = new Set<string>();
  const links: Attachment[] = [];
  for (const match of text.matchAll(URL_PATTERN)) {
    if (seen.has(match[0])) continue;
    seen.add(match[0]);
    links.push({ kind: "link", url: match[0] });
  }
  return links;
}

export function filterContext(filter: TimelineFilter, items: ReadonlyMap<string, NotesItem>): NotesContext | null {
  if (filter.kind === "context") return filter.context;
  if (filter.kind === "project") return items.get(filter.projectId)?.context ?? null;
  return null;
}
