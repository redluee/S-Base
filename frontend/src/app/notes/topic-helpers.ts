import type { NotesItem, NotesItemOf } from "@backend/shared/notes";

export function activeTopics(items: Iterable<NotesItem>): NotesItemOf<"topic">[] {
  const out: NotesItemOf<"topic">[] = [];
  for (const item of items) if (item.type === "topic" && !item.deletedAt && !item.archivedAt) out.push(item);
  return out.sort((a, b) => a.data.name.localeCompare(b.data.name, "nl"));
}

export function toggleTopic(topics: readonly string[], id: string): string[] {
  return topics.includes(id) ? topics.filter((x) => x !== id) : [...topics, id];
}

export function findTopicByName(topics: readonly NotesItemOf<"topic">[], name: string): NotesItemOf<"topic"> | undefined {
  const key = name.trim().toLowerCase();
  return topics.find((x) => x.data.name.trim().toLowerCase() === key);
}

export function visibleTopics(ids: readonly string[], get: (id: string) => NotesItem | undefined): NotesItemOf<"topic">[] {
  const out: NotesItemOf<"topic">[] = [];
  for (const id of ids) {
    const topic = get(id);
    if (topic?.type === "topic" && !topic.deletedAt && !topic.archivedAt) out.push(topic);
  }
  return out;
}
