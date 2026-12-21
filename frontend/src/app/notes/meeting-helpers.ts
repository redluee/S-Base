import type { NotesItem, NotesItemOf } from "@backend/shared/notes";
import { isVisible } from "./timeline-helpers";

const pad = (n: number) => String(n).padStart(2, "0");

export function toLocalInput(iso: string | null): string {
  const time = iso ? Date.parse(iso) : Number.NaN;
  if (Number.isNaN(time)) return "";
  const d = new Date(time);
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function fromLocalInput(value: string): string | null {
  const time = value ? Date.parse(value) : Number.NaN;
  return Number.isNaN(time) ? null : new Date(time).toISOString();
}

export function projectMeetings(items: Iterable<NotesItem>, projectId: string): NotesItemOf<"meeting">[] {
  const at = (m: NotesItemOf<"meeting">) => (m.data.startsAt ? Date.parse(m.data.startsAt) : m.createdAt);
  const meetings: NotesItemOf<"meeting">[] = [];
  for (const i of items) if (i.type === "meeting" && isVisible(i) && i.data.projectId === projectId) meetings.push(i);
  return meetings.sort((a, b) => at(b) - at(a) || a.id.localeCompare(b.id));
}

export function meetingEntries(items: Iterable<NotesItem>, meetingId: string): NotesItemOf<"entry">[] {
  const entries: NotesItemOf<"entry">[] = [];
  for (const i of items)
    if (i.type === "entry" && isVisible(i) && i.data.home?.type === "meeting" && i.data.home.id === meetingId) entries.push(i);
  return entries.sort((a, b) => a.createdAt - b.createdAt || a.id.localeCompare(b.id));
}

export function togglePerson(personIds: readonly string[], id: string): string[] {
  return personIds.includes(id) ? personIds.filter((p) => p !== id) : [...personIds, id];
}

export function visiblePeople(items: Iterable<NotesItem>): NotesItemOf<"person">[] {
  const people: NotesItemOf<"person">[] = [];
  for (const i of items) if (i.type === "person" && isVisible(i)) people.push(i);
  return people.sort((a, b) => a.data.name.localeCompare(b.data.name) || a.id.localeCompare(b.id));
}
