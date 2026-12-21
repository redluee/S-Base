import { describe, expect, it } from "bun:test";
import { findToTryList, openToTryItems, projectQuestions, questionFromEntry, toTryFromEntry } from "./action-helpers";
import { entry, makeItem } from "./test-items";

const DAY = 86_400_000;
const list = (kind: "toTry" | "other", createdAt = 1) => makeItem("list", { name: kind, kind }, { createdAt });
const listItem = (listId: string, text: string, doneAt: number | null = null, createdAt = 1) =>
  makeItem("listItem", { text, listId, attachment: null, forWhom: null, projectId: null, doneAt, sourceEntryId: null }, { createdAt });
const question = (projectId: string, lastTouched: number, state: "open" | "dropped" = "open") =>
  makeItem("question", { text: "?", state, answerEntryId: null, projectId, sourceEntryId: null, lastTouched });

describe("entry to question and to-try", () => {
  it("builds an open question linked to the entry and its project", () => {
    const e = entry("**Waarom** werkt dit?", {}, "p1");
    expect(questionFromEntry(e, 500)).toMatchObject({ text: "Waarom werkt dit?", state: "open", projectId: "p1", sourceEntryId: e.id, lastTouched: 500 });
  });

  it("builds a to-try item from the first line, also without project", () => {
    const e = entry("Bakkerij proberen\nmeer tekst");
    expect(toTryFromEntry(e, "l1")).toMatchObject({ text: "Bakkerij proberen", listId: "l1", projectId: null, sourceEntryId: e.id, doneAt: null });
  });
});

describe("to-try list", () => {
  it("finds the oldest visible toTry list", () => {
    const a = list("toTry", 5);
    const b = list("toTry", 2);
    expect(findToTryList([list("other", 1), a, b])?.id).toBe(b.id);
    expect(findToTryList([list("other")])).toBeNull();
    const gone = list("toTry");
    gone.deletedAt = 3;
    expect(findToTryList([gone])).toBeNull();
  });

  it("lists open items of toTry lists only", () => {
    const l = list("toTry");
    const o = list("other");
    const items = [l, o, listItem(l.id, "b", null, 2), listItem(l.id, "a", null, 1), listItem(l.id, "klaar", 9), listItem(o.id, "boodschap")];
    expect(openToTryItems(items).map((i) => i.data.text)).toEqual(["a", "b"]);
  });
});

describe("project questions", () => {
  it("separates quiet questions and skips answered or other projects", () => {
    const now = 100 * DAY;
    const fresh = question("p", now - DAY);
    const old = question("p", now - 40 * DAY);
    const result = projectQuestions([fresh, old, question("p", now, "dropped"), question("q", now)], "p", now);
    expect(result.open.map((q) => q.id)).toEqual([fresh.id]);
    expect(result.quiet.map((q) => q.id)).toEqual([old.id]);
  });
});
