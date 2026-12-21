import { firstLine, type NotesItem, type NotesItemOf, type PageData } from "@backend/shared/notes";
import type { NotesVersion } from "@backend/types/notes";
import { t } from "@/lib/lang";

export type TopicMember = NotesItemOf<"entry"> | NotesItemOf<"page">;

export function topicMembers(items: Iterable<NotesItem>, topicId: string): TopicMember[] {
  const found: TopicMember[] = [];
  for (const item of items) {
    if (item.deletedAt !== null || item.archivedAt !== null) continue;
    if ((item.type === "entry" || item.type === "page") && item.data.topics.includes(topicId)) found.push(item);
  }
  return found.sort((a, b) => b.createdAt - a.createdAt);
}

export function memberTitle(item: TopicMember): string {
  if (item.type === "page") return item.data.title.trim() || t("notes.page.untitled");
  return firstLine(item.data.text) || t("notes.page.untitled");
}

export function pageVersions(versions: readonly NotesVersion[]): NotesVersion[] {
  return versions.filter((v) => v.item.type === "page").sort((a, b) => b.revision - a.revision);
}

export function versionPageData(version: NotesVersion): PageData | null {
  return version.item.type === "page" ? version.item.data : null;
}

export function isSamePage(a: PageData, b: PageData): boolean {
  return a.title === b.title && a.body === b.body && a.projectId === b.projectId && a.topics.join() === b.topics.join();
}

export function toggleId(ids: readonly string[], id: string): string[] {
  return ids.includes(id) ? ids.filter((x) => x !== id) : [...ids, id];
}

export function copyPage(page: NotesItemOf<"page">, projectName: string | null, topicNames: string[]): string {
  const meta = [
    ...(projectName ? [`- ${t("notes.page.project")}: ${projectName}`] : []),
    ...(topicNames.length > 0 ? [`- ${t("notes.page.topics")}: ${topicNames.join(", ")}`] : []),
  ];
  return [`# ${page.data.title.trim() || t("notes.page.untitled")}`, "", page.data.body.trim(), "", ...meta].join("\n").trimEnd();
}
