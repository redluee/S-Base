import { describe, expect, it } from "bun:test";
import { entry, project, task, toMap } from "./test-items";
import {
  dayKey,
  extractLinks,
  filterChips,
  filterContext,
  filterKey,
  groupByDay,
  neighbourFilter,
  parseFilterKey,
  pinnedProjects,
  timelineRows,
} from "./timeline-helpers";

const day1 = new Date(2026, 11, 19, 9).getTime();
const day2 = new Date(2026, 11, 20, 9).getTime();

describe("timeline rows", () => {
  it("shows entries and done tasks oldest first and hides archived and deleted items", () => {
    const items = [
      entry("later", { createdAt: day2 }),
      entry("earlier", { createdAt: day1 }),
      entry("archived", { createdAt: day1, archivedAt: day2 }),
      entry("deleted", { createdAt: day1, deletedAt: day2 }),
      task("open", null, "m"),
      task("done", null, "n", {}, day1 + 1000),
      project("p"),
    ];
    const rows = timelineRows(items, { kind: "all" });
    expect(rows.map((r) => (r.item.type === "entry" ? r.item.data.text : r.item.data.title))).toEqual([
      "earlier",
      "done",
      "later",
    ]);
    expect(groupByDay(rows).map((d) => [d.day, d.rows.length])).toEqual([
      [dayKey(day1), 2],
      [dayKey(day2), 1],
    ]);
  });

  it("filters by context, missing home and project", () => {
    const items = [
      entry("work", { context: "work" }),
      entry("homed", { context: "college" }, "p1"),
      task("in project", "p1", "m", {}, day1),
    ];
    expect(timelineRows(items, { kind: "context", context: "work" })).toHaveLength(1);
    expect(timelineRows(items, { kind: "noHome" })).toHaveLength(1);
    expect(timelineRows(items, { kind: "project", projectId: "p1" })).toHaveLength(2);
  });
});

describe("filters", () => {
  it("round-trips filter keys and falls back to all", () => {
    for (const filter of [{ kind: "noHome" }, { kind: "context", context: "zzp" }, { kind: "project", projectId: "x" }] as const)
      expect(parseFilterKey(filterKey(filter))).toEqual(filter);
    expect(parseFilterKey("context:nope")).toEqual({ kind: "all" });
    expect(parseFilterKey(null)).toEqual({ kind: "all" });
  });

  it("builds chips with at most five pinned projects and swipes between them", () => {
    const projects = ["a", "b", "c", "d", "e", "f"].map((n) => project(n, {}, true));
    const pinned = pinnedProjects([...projects, project("loose")]);
    expect(pinned.map((p) => p.data.name)).toEqual(["a", "b", "c", "d", "e"]);
    const chips = filterChips(pinned);
    expect(chips).toHaveLength(11);
    expect(neighbourFilter(chips, { kind: "all" }, -1)).toEqual({ kind: "all" });
    expect(neighbourFilter(chips, { kind: "all" }, 1)).toEqual({ kind: "context", context: "college" });
  });

  it("derives the capture context from the filter", () => {
    const p = project("p", { context: "zzp" });
    expect(filterContext({ kind: "project", projectId: p.id }, toMap([p]))).toBe("zzp");
    expect(filterContext({ kind: "context", context: "work" }, toMap([]))).toBe("work");
    expect(filterContext({ kind: "all" }, toMap([]))).toBeNull();
  });
});

describe("extractLinks", () => {
  it("finds unique links without trailing punctuation", () => {
    expect(extractLinks("zie https://example.com/a. en (https://example.com/b) of https://example.com/a")).toEqual([
      { kind: "link", url: "https://example.com/a" },
      { kind: "link", url: "https://example.com/b" },
    ]);
  });
});
