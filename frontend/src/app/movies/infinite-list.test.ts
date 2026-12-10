import { describe, expect, it } from "bun:test";
import { appendUnique, canLoadMore, staggerIndex } from "./infinite-list";

const key = (item: { id: string }) => item.id;

describe("appendUnique", () => {
  it("appends new items in order and skips keys already shown", () => {
    const existing = [{ id: "a" }, { id: "b" }];
    expect(appendUnique(existing, [{ id: "b" }, { id: "c" }, { id: "c" }, { id: "d" }], key).map(key)).toEqual([
      "a",
      "b",
      "c",
      "d",
    ]);
  });

  it("returns the same array when nothing is new", () => {
    const existing = [{ id: "a" }];
    expect(appendUnique(existing, [{ id: "a" }], key)).toBe(existing);
    expect(appendUnique(existing, [], key)).toBe(existing);
  });
});

describe("canLoadMore", () => {
  it("loads only with more pages, nothing in flight and no error", () => {
    expect(canLoadMore({ hasMore: true, loading: false, error: "" })).toBe(true);
    expect(canLoadMore({ hasMore: false, loading: false, error: "" })).toBe(false);
    expect(canLoadMore({ hasMore: true, loading: true, error: "" })).toBe(false);
    expect(canLoadMore({ hasMore: true, loading: false, error: "Mislukt" })).toBe(false);
  });
});

describe("staggerIndex", () => {
  it("restarts per page and caps the delay", () => {
    expect(staggerIndex(3, 30)).toBe(3);
    expect(staggerIndex(31, 30)).toBe(1);
    expect(staggerIndex(25, 30)).toBe(10);
    expect(staggerIndex(4, 0)).toBe(4);
  });
});
