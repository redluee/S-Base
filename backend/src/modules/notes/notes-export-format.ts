import { type NotesItem, itemBody, itemTitle } from "../../shared/notes";
import { savedUploadNameSource, UPLOAD_URL_PREFIX } from "../../utils/uploads";

const GENERIC_CONTEXT = "geen-context";

export function contextFolder(item: NotesItem): string {
  return item.context ?? GENERIC_CONTEXT;
}

export function slugOf(text: string): string {
  const slug = text
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 60);
  return slug || "zonder-titel";
}

function iso(ms: number): string {
  return new Date(ms).toISOString();
}

function quote(value: string): string {
  return JSON.stringify(value);
}

function statusFields(item: NotesItem): [string, string][] {
  switch (item.type) {
    case "project":
      return [["status", item.data.status]];
    case "question":
      return [["status", item.data.state]];
    case "deliverable":
      return [["status", item.data.status]];
    case "task":
      return [["status", item.data.doneAt ? "done" : "open"]];
    case "listItem":
      return [["status", item.data.doneAt ? "done" : "open"]];
    case "meeting":
      return item.data.startsAt ? [["startsAt", quote(item.data.startsAt)]] : [];
    default:
      return [];
  }
}

function topicsOf(item: NotesItem): string[] {
  return item.type === "entry" || item.type === "page" ? item.data.topics : [];
}

const LINKED_UPLOAD = new RegExp(`${UPLOAD_URL_PREFIX}${savedUploadNameSource("notes")}`, "g");

function stringsOf(value: unknown): string[] {
  if (typeof value === "string") return [value];
  if (Array.isArray(value)) return value.flatMap(stringsOf);
  if (value && typeof value === "object") return Object.values(value).flatMap(stringsOf);
  return [];
}

function linkedUploads(item: NotesItem): string[] {
  return stringsOf(item.data).flatMap((text) => text.match(LINKED_UPLOAD) ?? []);
}

function mediaOf(item: NotesItem): string[] {
  const linked = linkedUploads(item);
  if (item.type === "entry") return [...item.data.attachments.map((a) => a.url), ...linked];
  if (item.type === "listItem" && item.data.attachment) return [item.data.attachment.url, ...linked];
  return linked;
}

export function mediaUrls(items: NotesItem[]): string[] {
  return [...new Set(items.flatMap(mediaOf).filter((url) => url.startsWith("/api/uploads/")))];
}

export function toMarkdown(item: NotesItem): string {
  const lines = [
    "---",
    `type: ${item.type}`,
    `created: ${iso(item.createdAt)}`,
    `updated: ${iso(item.updatedAt)}`,
    `context: ${item.context ?? "null"}`,
    `subcategory: ${item.subcategory ?? "null"}`,
    `topics: [${topicsOf(item).map(quote).join(", ")}]`,
    `private: ${item.private}`,
    `archived: ${item.archivedAt !== null}`,
    ...statusFields(item).map(([key, value]) => `${key}: ${value}`),
    "---",
    "",
  ];
  const title = itemTitle(item);
  const body = itemBody(item);
  if (title && item.type !== "entry") lines.push(`# ${title}`, "");
  if (body) lines.push(body, "");
  return lines.join("\n");
}

export function exportPaths(items: NotesItem[]): Map<string, NotesItem> {
  const files = new Map<string, NotesItem>();
  for (const item of items) {
    const dir = `${contextFolder(item)}/${item.type}`;
    const slug = slugOf(itemTitle(item));
    let path = `${dir}/${slug}.md`;
    if (files.has(path)) path = `${dir}/${slug}-${item.id.slice(0, 8)}.md`;
    files.set(path, item);
  }
  return files;
}
