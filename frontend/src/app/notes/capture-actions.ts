import { firstLine, type NotesItemOf } from "@backend/shared/notes";
import { entryToQuestion, entryToToTry } from "./entry-conversions";
import { appendPosition, projectTasks } from "./project-helpers";
import { homeProjectId } from "./action-helpers";
import type { NotesStore } from "./store-types";

export type CaptureKind = "task" | "question" | "toTry";

export function convertCapturedEntry(store: NotesStore, entry: NotesItemOf<"entry">, kind: CaptureKind): void {
  if (kind === "question") {
    entryToQuestion(store, entry);
    return;
  }
  if (kind === "toTry") {
    entryToToTry(store, entry);
    return;
  }
  const projectId = homeProjectId(entry);
  const tasks = projectId ? projectTasks(store.items.values(), projectId) : [];
  store.create({
    type: "task",
    context: entry.context,
    subcategory: entry.subcategory,
    private: entry.private,
    data: {
      title: firstLine(entry.data.text).replaceAll("**", ""),
      notes: "",
      projectId,
      position: appendPosition(tasks),
      dueDate: null,
      doneAt: null,
      sourceEntryId: entry.id,
      sourceMeetingId: null,
    },
  });
}
