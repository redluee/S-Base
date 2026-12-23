import { describe, expect, test } from "bun:test";
import { makeGroup, makeItem } from "../engine/test-data";
import { buildChecklist, completionEvents, completionState, laterRank } from "./checklist-model";

const L = "list-1";
const MONDAY = new Date("2026-03-02T10:00:00Z");
const TUESDAY = new Date("2026-03-03T10:00:00Z");

const alpha = makeGroup(L, { id: "g-a", name: "Alpha", position: 1, schedule: "daily" });
const beta = makeGroup(L, { id: "g-b", name: "Beta", position: 2, schedule: "wed" });
const gamma = makeGroup(L, { id: "g-c", name: "Gamma", position: 3, schedule: "mon" });
const groups = [beta, alpha, gamma];
const items = [
  makeItem(L, { id: "i1", groupId: "g-a", title: "A1", position: 1 }),
  makeItem(L, { id: "i2", groupId: "g-a", title: "A2", position: 2 }),
  makeItem(L, { id: "i3", groupId: "g-b", title: "B1", position: 1 }),
  makeItem(L, { id: "i4", groupId: null, title: "Los", position: 1 }),
  makeItem(L, { id: "i5", groupId: "g-c", title: "C1", position: 1 }),
  makeItem(L, { id: "i6", groupId: "g-gone", title: "Wees", position: 2 }),
];

describe("buildChecklist", () => {
  test("ungrouped first, then groups by position; later groups split off", () => {
    const model = buildChecklist({ groups, items, checks: [], now: MONDAY });
    expect(model.due.map((s) => s.id)).toEqual(["ungrouped", "g-a", "g-c"]);
    expect(model.later.map((s) => s.id)).toEqual(["g-b"]);
    expect(model.due[0].rows.map((r) => r.item.id)).toEqual(["i4", "i6"]);
  });

  test("the same group moves with the weekday", () => {
    const model = buildChecklist({ groups, items, checks: [], now: TUESDAY });
    expect(model.due.map((s) => s.id)).toEqual(["ungrouped", "g-a"]);
    expect(model.later.map((s) => s.id)).toEqual(["g-b", "g-c"]);
  });

  test("checks count per schedule day and agree with runProgress", () => {
    const checks = [
      { itemId: "i1", day: "2026-03-02" },
      { itemId: "i4", day: "" },
      { itemId: "i2", day: "2026-03-01" },
    ];
    const model = buildChecklist({ groups, items, checks, now: MONDAY });
    expect(model.due.find((s) => s.id === "g-a")?.done).toBe(1);
    expect(model.due.find((s) => s.id === "ungrouped")?.done).toBe(1);
    expect(model.progress).toEqual({ done: 2, total: 5 });
    const sum = model.due.reduce((n, s) => n + s.done, 0);
    expect(sum).toBe(model.progress.done);
  });

  test("empty sections are hidden unless asked for", () => {
    expect(buildChecklist({ groups: [alpha], items: [], checks: [], now: MONDAY }).due).toHaveLength(0);
    expect(buildChecklist({ groups: [alpha], items: [], checks: [], now: MONDAY, showEmpty: true }).due).toHaveLength(2);
  });
});

test("laterRank counts days ahead", () => {
  expect(laterRank("tue", MONDAY)).toBe(1);
  expect(laterRank("sun", MONDAY)).toBe(6);
  expect(laterRank("mon", TUESDAY)).toBe(6);
});

describe("completionEvents", () => {
  const model = (checks: { itemId: string; day: string }[]) =>
    completionState(buildChecklist({ groups: [alpha], items: items.slice(0, 2), checks, now: MONDAY }));
  const one = model([{ itemId: "i1", day: "2026-03-02" }]);
  const both = model([
    { itemId: "i1", day: "2026-03-02" },
    { itemId: "i2", day: "2026-03-02" },
  ]);

  test("no events on first render", () => {
    expect(completionEvents(null, both)).toEqual({ sections: [], all: false });
  });
  test("a section and the whole run complete together", () => {
    expect(completionEvents(one, both)).toEqual({ sections: ["g-a"], all: true });
  });
  test("unticking again fires nothing", () => {
    expect(completionEvents(both, one)).toEqual({ sections: [], all: false });
  });
});
