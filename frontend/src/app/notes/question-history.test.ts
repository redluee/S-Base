import { describe, expect, test } from "bun:test";
import type { NotesItem, QuestionState } from "@backend/shared/notes";
import type { NotesVersion } from "@backend/types/notes";
import { previousWordings } from "./question-history";

const version = (revision: number, text: string, state: QuestionState = "open"): NotesVersion => ({
  revision,
  baseRevision: revision - 1,
  deviceId: "d",
  conflict: false,
  createdAt: revision * 1000,
  item: {
    id: "q",
    type: "question",
    createdAt: 1,
    updatedAt: revision * 1000,
    revision,
    seq: revision,
    context: null,
    subcategory: null,
    private: false,
    conflict: false,
    archivedAt: null,
    deletedAt: null,
    data: { text, state, answerEntryId: null, projectId: null, sourceEntryId: null, lastTouched: 1 },
  } as NotesItem,
});

describe("previousWordings", () => {
  test("lists earlier texts newest first, skipping the current one and state-only edits", () => {
    const versions = [version(1, "Eerste"), version(2, "Tweede"), version(3, "Tweede", "answered"), version(4, "Derde")];
    expect(previousWordings(versions, "Derde")).toEqual([
      { text: "Tweede", at: 3000 },
      { text: "Eerste", at: 1000 },
    ]);
  });

  test("is empty for a question that was never reworded", () => {
    expect(previousWordings([version(1, "Een"), version(2, "Een", "dropped")], "Een")).toEqual([]);
  });
});
