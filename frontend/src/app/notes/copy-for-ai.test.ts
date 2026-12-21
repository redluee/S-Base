import { describe, expect, it } from "bun:test";
import { copyEntry, copyPickUp, copyProject, copyToTry } from "./copy-for-ai";
import { pickUp } from "./project-helpers";
import { entry, makeItem, project, task, toMap } from "./test-items";

const DAY = 86_400_000;
const now = 100 * DAY;

describe("copy for AI", () => {
  it("copies an entry with context, home and date", () => {
    const p = project("Minor", { context: "college" });
    const e = entry("**Idee** voor sprint\nmeer", { context: "college", subcategory: "minor", createdAt: 0 }, p.id);
    const md = copyEntry(e, p);
    expect(md).toContain("# Idee voor sprint");
    expect(md).toContain("**Idee** voor sprint\nmeer");
    expect(md).toContain("- Thuis: Minor");
    expect(md).toContain("(minor)");
    expect(md).toContain("- Datum: 1970-01-01");
  });

  it("copies a private entry without a home", () => {
    const e = entry("geheim", { private: true });
    const md = copyEntry(e, undefined);
    expect(md).toContain("geheim");
    expect(md).not.toContain("Thuis");
  });

  it("copies a project with ordered open tasks, questions, pinned and recent entries", () => {
    const p = project("Plan", { context: "work" });
    p.data.goal = "Lanceren";
    const pinned = entry("vast ding", { createdAt: 1 * DAY }, p.id);
    pinned.data.pinned = true;
    const items = toMap([
      p,
      task("tweede", p.id, "n"),
      task("eerste", p.id, "m"),
      task("klaar", p.id, "a", {}, 5),
      pinned,
      entry("recent", { createdAt: 50 * DAY }, p.id),
      makeItem("question", { text: "Wanneer?", state: "open", answerEntryId: null, projectId: p.id, sourceEntryId: null, lastTouched: now }),
      makeItem("question", { text: "Beantwoord", state: "answered", answerEntryId: null, projectId: p.id, sourceEntryId: null, lastTouched: now }),
    ]);
    const md = copyProject(p, items, now);
    expect(md).toContain("# Plan");
    expect(md).toContain("- Doel: Lanceren");
    expect(md.indexOf("1. eerste")).toBeLessThan(md.indexOf("2. tweede"));
    expect(md).not.toContain("klaar");
    expect(md).toContain("- Wanneer?");
    expect(md).not.toContain("Beantwoord");
    expect(md).toContain("> vast ding");
    expect(md).toContain("- 1970-02-20: recent");
  });

  it("copies the pick-up card", () => {
    const p = project("Plan");
    const items = toMap([p, task("stap", p.id, "m", { createdAt: now - 3 * DAY }), entry("laatst", { createdAt: now - DAY }, p.id)]);
    const md = copyPickUp(p, pickUp(items, p.id), now);
    expect(md).toContain("- Volgende stap: stap (3 dagen geleden)");
    expect(md).toContain("laatst (1 dagen geleden)");
    expect(md).toContain("- Open taken: 1");
  });

  it("copies only open to-try items", () => {
    const l = makeItem("list", { name: "Proberen", kind: "toTry" });
    const item = (text: string, doneAt: number | null) =>
      makeItem("listItem", { text, listId: l.id, attachment: null, forWhom: null, projectId: null, doneAt, sourceEntryId: null });
    const md = copyToTry([l, item("open", null), item("klaar", 3)]);
    expect(md).toContain("- open");
    expect(md).not.toContain("klaar");
  });
});
