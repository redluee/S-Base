import type { NotesItem, NotesItemOf } from "@backend/shared/notes";
import { isVisible } from "./timeline-helpers";

type Page = NotesItemOf<"page">;

export function projectPages(items: Iterable<NotesItem>, projectId: string): Page[] {
  const pages: Page[] = [];
  for (const item of items) if (item.type === "page" && isVisible(item) && item.data.projectId === projectId) pages.push(item);
  return pages.sort((a, b) => b.updatedAt - a.updatedAt);
}
