import { describe, expect, it } from "bun:test";
import { parseScreen, recall, remember, sameOrNext, serializeScreen, shouldRestore } from "./screen-memory";

describe("screen memory", () => {
  it("recalls what was remembered", () => {
    remember("test.key", { a: 1 });
    expect(recall<{ a: number }>("test.key")).toEqual({ a: 1 });
    expect(recall("test.missing")).toBeUndefined();
  });

  it("keeps the current object when a refetch has the same content", () => {
    const current = { items: [1, 2], hasMore: true };
    expect(sameOrNext(current, { items: [1, 2], hasMore: true })).toBe(current);
    const changed = { items: [1, 3], hasMore: true };
    expect(sameOrNext(current, changed)).toBe(changed);
    expect(sameOrNext(null, changed)).toBe(changed);
  });

  it("restores only for the same tab, a real offset and a recent Back", () => {
    const mark = { tab: "voor-jou", y: 1200 };
    expect(shouldRestore(mark, "voor-jou", 1000, 2000)).toBe(true);
    expect(shouldRestore(mark, "gezien", 1000, 2000)).toBe(false);
    expect(shouldRestore({ tab: "voor-jou", y: 0 }, "voor-jou", 1000, 2000)).toBe(false);
    expect(shouldRestore(mark, "voor-jou", 1000, 9000)).toBe(false);
    expect(shouldRestore(null, "voor-jou", 1000, 2000)).toBe(false);
  });

  it("reads back a saved screen for the same user only", () => {
    const screen = { userId: 7, mark: { tab: "voor-jou", y: 4000 }, values: [["voorJou.genre", "Action"]] as [string, unknown][] };
    const raw = serializeScreen(screen);
    expect(parseScreen(raw, 7)).toEqual(screen);
    expect(parseScreen(raw, 8)).toBeNull();
    expect(parseScreen(raw, null)).toBeNull();
  });

  it("ignores a broken saved screen", () => {
    for (const raw of [null, "", "{", "null", '{"userId":7}', '{"userId":7,"mark":{"y":1}}']) expect(parseScreen(raw, 7)).toBeNull();
  });
});
