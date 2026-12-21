import { firstLine, type NotesItem, type NotesItemOf } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { openToTryItems, projectQuestions, stripMarks } from "./action-helpers";
import { openTasks, type PickUp, projectEntries, projectTasks } from "./project-helpers";
import { dayKey } from "./timeline-helpers";

type Entry = NotesItemOf<"entry">;
type Project = NotesItemOf<"project">;

const RECENT_ENTRIES = 5;

function contextLine(item: NotesItem): string {
  if (!item.context) return "";
  const sub = item.subcategory ? ` (${item.subcategory})` : "";
  return `${t(`notes.context.${item.context}`)}${sub}`;
}

function meta(label: string, value: string): string[] {
  return value ? [`- ${label}: ${value}`] : [];
}

function quote(text: string): string {
  return text
    .trim()
    .split("\n")
    .map((line) => `> ${line}`)
    .join("\n");
}

function entryLine(entry: Entry): string {
  return `- ${dayKey(entry.createdAt)}: ${stripMarks(firstLine(entry.data.text))}`;
}

export function copyEntry(entry: Entry, home: NotesItem | undefined): string {
  const homeName = home ? homeTitle(home) : "";
  return [
    `# ${stripMarks(firstLine(entry.data.text)) || t("notes.ai.entry")}`,
    "",
    entry.data.text.trim(),
    "",
    ...meta(t("notes.ai.context"), contextLine(entry)),
    ...meta(t("notes.ai.home"), homeName),
    ...meta(t("notes.ai.date"), dayKey(entry.createdAt)),
  ].join("\n");
}

function homeTitle(item: NotesItem): string {
  if (item.type === "project" || item.type === "person" || item.type === "list") return item.data.name;
  if (item.type === "meeting") return item.data.title;
  return "";
}

function bullets(lines: string[]): string[] {
  return lines.length > 0 ? lines : [`- ${t("notes.ai.none")}`];
}

export function copyProject(project: Project, items: ReadonlyMap<string, NotesItem>, now: number): string {
  const all = [...items.values()];
  const tasks = openTasks(projectTasks(all, project.id));
  const { open, quiet } = projectQuestions(all, project.id, now);
  const entries = projectEntries(all, project.id);
  const pinned = entries.filter((e) => e.data.pinned);
  const recent = entries.filter((e) => !e.data.pinned).slice(-RECENT_ENTRIES).reverse();
  return [
    `# ${project.data.name}`,
    "",
    ...meta(t("notes.ai.goal"), project.data.goal.trim()),
    ...meta(t("notes.ai.status"), t(`notes.status.${project.data.status}`)),
    ...meta(t("notes.ai.context"), contextLine(project)),
    "",
    `## ${t("notes.ai.openTasks")}`,
    ...bullets(tasks.map((task, i) => `${i + 1}. ${task.data.title}`)),
    "",
    `## ${t("notes.ai.openQuestions")}`,
    ...bullets([...open, ...quiet].map((q) => `- ${q.data.text}`)),
    "",
    `## ${t("notes.ai.pinned")}`,
    ...bullets(pinned.flatMap((e) => [`### ${dayKey(e.createdAt)}`, quote(e.data.text), ""])),
    "",
    `## ${t("notes.ai.recent")}`,
    ...bullets(recent.map(entryLine)),
  ].join("\n");
}

export function copyPickUp(project: Project, card: PickUp, now: number): string {
  const days = (at: number) => Math.floor((now - at) / 86_400_000);
  return [
    `# ${project.data.name}: ${t("notes.ai.pickUp")}`,
    "",
    ...meta(t("notes.ai.next"), card.next ? `${card.next.data.title} (${t("notes.ai.daysAgo", { n: String(days(card.next.createdAt)) })})` : t("notes.ai.none")),
    ...meta(
      t("notes.ai.lastEntry"),
      card.lastEntry ? `${stripMarks(firstLine(card.lastEntry.data.text))} (${t("notes.ai.daysAgo", { n: String(days(card.lastEntry.createdAt)) })})` : t("notes.ai.none"),
    ),
    `- ${t("notes.ai.openTasks")}: ${card.openTasks}`,
    `- ${t("notes.ai.openQuestions")}: ${card.openQuestions}`,
    ...(card.pinned.length > 0 ? ["", `## ${t("notes.ai.pinned")}`, ...card.pinned.map(entryLine)] : []),
  ].join("\n");
}

export function copyToTry(items: Iterable<NotesItem>): string {
  const open = openToTryItems(items);
  return [`# ${t("notes.ai.toTry")}`, "", ...bullets(open.map((i) => `- ${i.data.text}`))].join("\n");
}
