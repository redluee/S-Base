import type { NotesContext, NotesItem } from "@backend/shared/notes";

const CONTEXTS: (NotesContext | null)[] = ["work", "college", "zzp", "private", null];
const WORDS = ["notitie", "idee", "overleg", "taak", "vraag", "test", "plan", "schets", "review", "stap"];

function synthetic(index: number, at: number, type: "entry" | "task"): NotesItem {
  const text = `${WORDS[index % WORDS.length]} ${index} https://example.com/${index}`;
  const base = {
    id: `synthetic-${String(index).padStart(6, "0")}`,
    createdAt: at,
    updatedAt: at,
    revision: 1,
    seq: index + 1,
    context: CONTEXTS[index % CONTEXTS.length] ?? null,
    subcategory: null,
    private: false,
    conflict: false,
    archivedAt: null,
    deletedAt: index % 97 === 0 ? at : null,
  };
  if (type === "task")
    return {
      ...base,
      type,
      data: {
        title: text,
        notes: "",
        projectId: null,
        position: "m",
        dueDate: null,
        doneAt: at,
        sourceEntryId: null,
        sourceMeetingId: null,
      },
    };
  return {
    ...base,
    type,
    data: { text, attachments: [], home: null, topics: [], pinned: false, journal: false },
  };
}

export function syntheticYear(end: number, perDay = 10, days = 365): NotesItem[] {
  const items: NotesItem[] = [];
  const start = end - days * 86_400_000;
  for (let day = 0; day < days; day += 1)
    for (let n = 0; n < perDay; n += 1) {
      const index = day * perDay + n;
      const at = start + day * 86_400_000 + 8 * 3_600_000 + n * 3_000_000;
      items.push(synthetic(index, at, n % 5 === 4 ? "task" : "entry"));
    }
  return items.reverse();
}
