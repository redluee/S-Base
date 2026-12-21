import { describe, expect, it } from "bun:test";
import {
  firstLine,
  inheritFrom,
  isPurgeDue,
  isQuietQuestion,
  isStaleProject,
  isValidSubcategory,
  type QuestionData,
} from "./notes";

const DAY = 86_400_000;

describe("notes shared rules", () => {
  it("validates subcategories per context", () => {
    expect(isValidSubcategory("college", "minor")).toBe(true);
    expect(isValidSubcategory("work", "minor")).toBe(false);
    expect(isValidSubcategory(null, "it")).toBe(false);
    expect(isValidSubcategory(null, null)).toBe(true);
  });

  it("purges after thirty days in the trash", () => {
    const now = 100 * DAY;
    expect(isPurgeDue({ deletedAt: null }, now)).toBe(false);
    expect(isPurgeDue({ deletedAt: now - 29 * DAY }, now)).toBe(false);
    expect(isPurgeDue({ deletedAt: now - 30 * DAY }, now)).toBe(true);
  });

  it("folds open questions untouched for thirty days", () => {
    const now = 100 * DAY;
    const q: QuestionData = {
      text: "q",
      state: "open",
      answerEntryId: null,
      projectId: null,
      sourceEntryId: null,
      lastTouched: now - 30 * DAY,
    };
    expect(isQuietQuestion(q, now)).toBe(true);
    expect(isQuietQuestion({ ...q, state: "answered" }, now)).toBe(false);
    expect(isQuietQuestion({ ...q, lastTouched: now - DAY }, now)).toBe(false);
  });

  it("marks projects stale after fourteen days", () => {
    expect(isStaleProject(0, 14 * DAY)).toBe(true);
    expect(isStaleProject(DAY, 14 * DAY)).toBe(false);
  });

  it("inherits from the parent or falls back", () => {
    const fallback = { context: "work" as const, subcategory: null, private: false };
    expect(inheritFrom(null, fallback)).toEqual(fallback);
    expect(inheritFrom({ context: "zzp", subcategory: "it", private: true }, fallback)).toEqual({
      context: "zzp",
      subcategory: "it",
      private: true,
    });
  });

  it("takes the first non-empty line", () => {
    expect(firstLine("\n  hello\nworld")).toBe("hello");
  });
});
