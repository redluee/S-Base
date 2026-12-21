import { firstLine, type NotesItem, type NotesItemOf } from "@backend/shared/notes";
import { homeProjectId } from "./action-helpers";
import { entryToQuestion, entryToToTry } from "./entry-conversions";
import { appendPosition, projectTasks } from "./project-helpers";
import type { NotesStore } from "./store-types";

export type CaptureKind = "task" | "question" | "toTry";

type Entry = NotesItemOf<"entry">;

export function entryToTask(store: NotesStore, entry: Entry): NotesItemOf<"task"> {
  const projectId = homeProjectId(entry);
  const tasks = projectId ? projectTasks(store.items.values(), projectId) : [];
  return store.create({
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

export function convertCapturedEntry(store: NotesStore, entry: Entry, kind: CaptureKind): NotesItem {
  if (kind === "question") return entryToQuestion(store, entry);
  if (kind === "toTry") return entryToToTry(store, entry);
  return entryToTask(store, entry);
}

export const CAPTURE_SAVED_KEY: Record<CaptureKind, string> = {
  task: "notes.capture.savedTask",
  question: "notes.capture.savedQuestion",
  toTry: "notes.capture.savedToTry",
};
