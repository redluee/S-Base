import { describe, expect, it } from "bun:test";
import { agoParts, appendPosition, captureInherit, foldOlder, nextView, pickUp, sinceVisitIndex } from "./project-helpers";
import { entry, makeItem, project, task, toMap } from "./test-items";

const DAY = 86_400_000;
const now = 100 * DAY;

describe("pick-up card", () => {
  it("takes the top open task by position, the last entry and the pinned entries", () => {
    const p = project("p");
    const pinned = entry("vast", { createdAt: 5 }, p.id);
    pinned.data.pinned = true;
    const items = toMap([
      p,
      task("second", p.id, "n"),
      task("first", p.id, "m"),
      task("done", p.id, "a", {}, 10),
      pinned,
      entry("laatste", { createdAt: 9 }, p.id),
      entry("elders", { createdAt: 20 }),
      makeItem("question", { text: "?", state: "open", answerEntryId: null, projectId: p.id, sourceEntryId: null, lastTouched: 0 }),
    ]);
    const card = pickUp(items, p.id);
    expect(card.next?.data.title).toBe("first");
    expect(card.lastEntry?.data.text).toBe("laatste");
    expect(card.openTasks).toBe(2);
    expect(card.openQuestions).toBe(1);
    expect(card.pinned.map((e) => e.data.text)).toEqual(["vast"]);
  });

  it("appends positions after the last one", () => {
    const pos = appendPosition([task("a", null, "m"), task("b", null, "mm")]);
    expect(pos > "mm").toBe(true);
    expect(appendPosition([])).toBe("m");
  });

  it("marks the first entry since the last visit and folds older weeks", () => {
    const entries = [entry("old", { createdAt: now - 10 * DAY }), entry("new", { createdAt: now - DAY })];
    expect(sinceVisitIndex(entries, now - 2 * DAY)).toBe(1);
    expect(sinceVisitIndex(entries, null)).toBe(-1);
    expect(foldOlder(entries, now).map((f) => f.folded)).toEqual([true, false]);
  });
});

describe("next view", () => {
  it("lists top tasks, stale projects, the next meeting and to-try items in one context", () => {
    const fresh = project("fresh", { context: "work", updatedAt: now - DAY });
    const stale = project("stale", { context: "work", updatedAt: now - 20 * DAY });
    const other = project("other", { context: "zzp", updatedAt: now });
    const list = makeItem("list", { name: "Proberen", kind: "toTry" });
    const items = toMap([
      fresh,
      stale,
      other,
      task("top", fresh.id, "m", { context: "work", updatedAt: now - DAY }),
      task("other task", other.id, "m", { context: "zzp" }),
      makeItem("meeting", { title: "Overleg", startsAt: new Date(now + DAY).toISOString(), kind: "normal", projectId: null, personIds: [], preparation: "agenda", summary: "", followUps: "" }, { context: "work" }),
      list,
      ...["a", "b", "c"].map((text) =>
        makeItem("listItem", { text, listId: list.id, attachment: null, forWhom: null, projectId: null, doneAt: null, sourceEntryId: null }, { context: "work" }),
      ),
    ]);
    const view = nextView(items, "work", now);
    expect(view.topTasks.map((x) => x.task.data.title)).toEqual(["top"]);
    expect(view.stale.map((p) => p.data.name)).toEqual(["stale"]);
    expect(view.meeting?.data.preparation).toBe("agenda");
    expect(view.toTry).toHaveLength(2);
  });
});

describe("capture inheritance", () => {
  it("inherits from the home project, else uses the chosen or last context", () => {
    const home = project("p", { context: "college", subcategory: "minor", private: true });
    expect(captureInherit(home, "work", "zzp")).toEqual({ context: "college", subcategory: "minor", private: true });
    expect(captureInherit(null, "work", "zzp")).toEqual({ context: "work", subcategory: null, private: false });
    expect(captureInherit(null, null, "zzp").context).toBe("zzp");
  });

  it("formats how long ago", () => {
    expect(agoParts(now - 30_000, now).key).toBe("notes.ago.now");
    expect(agoParts(now - 3 * 3_600_000, now)).toEqual({ key: "notes.ago.hours", n: 3 });
    expect(agoParts(now - 2 * DAY, now)).toEqual({ key: "notes.ago.days", n: 2 });
  });
});
