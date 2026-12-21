import {
  firstLine,
  isQuietQuestion,
  type ListItemData,
  type NotesItem,
  type NotesItemOf,
  type QuestionData,
} from "@backend/shared/notes";
import { isVisible } from "./timeline-helpers";

type Entry = NotesItemOf<"entry">;
type Question = NotesItemOf<"question">;
type ListItem = NotesItemOf<"listItem">;
type List = NotesItemOf<"list">;

export const stripMarks = (text: string) => text.replaceAll("**", "").trim();

export function homeProjectId(entry: Entry): string | null {
  return entry.data.home?.type === "project" ? entry.data.home.id : null;
}

export function questionFromEntry(entry: Entry, now: number): QuestionData {
  return {
    text: stripMarks(entry.data.text),
    state: "open",
    answerEntryId: null,
    projectId: homeProjectId(entry),
    sourceEntryId: entry.id,
    lastTouched: now,
  };
}

export function toTryFromEntry(entry: Entry, listId: string): ListItemData {
  return {
    text: stripMarks(firstLine(entry.data.text)),
    listId,
    attachment: null,
    forWhom: null,
    projectId: homeProjectId(entry),
    doneAt: null,
    sourceEntryId: entry.id,
  };
}

export function findToTryList(items: Iterable<NotesItem>): List | null {
  let found: List | null = null;
  for (const item of items) {
    if (item.type !== "list" || item.data.kind !== "toTry" || !isVisible(item)) continue;
    if (!found || item.createdAt < found.createdAt) found = item;
  }
  return found;
}

export function openToTryItems(items: Iterable<NotesItem>): ListItem[] {
  const all = [...items];
  const lists = new Set(all.filter((i) => i.type === "list" && i.data.kind === "toTry" && isVisible(i)).map((l) => l.id));
  return all
    .filter((i): i is ListItem => i.type === "listItem" && isVisible(i) && lists.has(i.data.listId) && i.data.doneAt === null)
    .sort((a, b) => a.createdAt - b.createdAt || a.id.localeCompare(b.id));
}

export function projectQuestions(items: Iterable<NotesItem>, projectId: string, now: number): { open: Question[]; quiet: Question[] } {
  const open: Question[] = [];
  const quiet: Question[] = [];
  for (const item of items) {
    if (item.type !== "question" || !isVisible(item) || item.data.projectId !== projectId || item.data.state !== "open") continue;
    (isQuietQuestion(item.data, now) ? quiet : open).push(item);
  }
  const byTouched = (a: Question, b: Question) => b.data.lastTouched - a.data.lastTouched;
  return { open: open.sort(byTouched), quiet: quiet.sort(byTouched) };
}

export const nowMs = () => Date.now();
