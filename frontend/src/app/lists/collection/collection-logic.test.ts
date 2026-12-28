import { describe, expect, test } from "bun:test";
import {
  authorsOf,
  byAuthor,
  nextStage,
  pageOf,
  parsePage,
  quoteCopyText,
  quoteTier,
  shuffled,
  stageCounts,
  stepIndex,
  swipeDirection,
} from "./collection-logic";

describe("stages", () => {
  test("cycles open, busy, done", () => {
    expect(nextStage("open")).toBe("busy");
    expect(nextStage("busy")).toBe("done");
    expect(nextStage("done")).toBe("open");
  });
  test("counts per stage", () => {
    expect(stageCounts([{ status: "open" }, { status: "done" }, { status: "open" }])).toEqual({ open: 2, busy: 0, done: 1 });
  });
});

describe("page", () => {
  test("parses digits, empty and zero clear, too high is capped", () => {
    expect(parsePage(" 123 ")).toBe(123);
    expect(parsePage("p. 45")).toBe(45);
    expect(parsePage("")).toBeNull();
    expect(parsePage("0")).toBeNull();
    expect(parsePage("1234567")).toBe(99_999);
  });
  test("only counts while busy and survives cached items without a page", () => {
    expect(pageOf({ status: "busy", page: 12 })).toBe(12);
    expect(pageOf({ status: "done", page: 12 })).toBeNull();
    expect(pageOf({ status: "open", page: 12 })).toBeNull();
    expect(pageOf({ status: "busy" })).toBeNull();
  });
});

describe("authors", () => {
  const items = [{ author: "Anna Voorbeeld" }, { author: " anna voorbeeld " }, { author: "Bram Test" }, { author: null }, { author: "" }];
  test("groups case-insensitively, most quoted first", () => {
    const found = authorsOf(items);
    expect(found.map((a) => [a.name, a.count])).toEqual([["Anna Voorbeeld", 2], ["Bram Test", 1]]);
  });
  test("filters by key, null keeps all", () => {
    expect(byAuthor(items, "bram test")).toHaveLength(1);
    expect(byAuthor(items, null)).toHaveLength(5);
  });
});

describe("quote helpers", () => {
  test("tier grows with length", () => {
    expect(quoteTier(10)).toBe(0);
    expect(quoteTier(100)).toBe(1);
    expect(quoteTier(200)).toBe(2);
    expect(quoteTier(400)).toBe(3);
    expect(quoteTier(2000)).toBe(4);
  });
  test("shuffle keeps all values and is deterministic with a seed", () => {
    let n = 0;
    const random = () => ((n += 0.37) % 1);
    const out = shuffled([1, 2, 3, 4, 5], random);
    expect([...out].sort()).toEqual([1, 2, 3, 4, 5]);
    n = 0;
    expect(shuffled([1, 2, 3, 4, 5], random)).toEqual(out);
  });
  test("step wraps", () => {
    expect(stepIndex(0, -1, 3)).toBe(2);
    expect(stepIndex(2, 1, 3)).toBe(0);
    expect(stepIndex(0, 1, 0)).toBe(0);
  });
  test("copy text with and without author", () => {
    expect(quoteCopyText({ title: "Hallo", author: "Anna" })).toBe("\u201CHallo\u201D \u2014 Anna");
    expect(quoteCopyText({ title: "Hallo", author: null })).toBe("\u201CHallo\u201D");
  });
  test("swipe needs a mostly horizontal move", () => {
    expect(swipeDirection(-80, 5)).toBe(1);
    expect(swipeDirection(80, 5)).toBe(-1);
    expect(swipeDirection(20, 0)).toBeNull();
    expect(swipeDirection(60, 80)).toBeNull();
  });
});
