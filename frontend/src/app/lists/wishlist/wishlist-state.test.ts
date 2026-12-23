import { describe, expect, test } from "bun:test";
import { makeGroup, makeItem, makeList } from "../engine/test-data";
import { effectiveFilter, euroDigits, FILTER_ALL, FILTER_NONE, openCount, splitWishes, toEuros, totalOf } from "./wishlist-state";

const list = makeList();
const anna = makeGroup(list.id, { name: "Persoon A" });

describe("splitWishes", () => {
  const items = [
    makeItem(list.id, { groupId: anna.id, priceCents: 1000 }),
    makeItem(list.id, { groupId: null, priceCents: 2500 }),
    makeItem(list.id, { groupId: anna.id, status: "done", doneAt: "2026-02-01T10:00:00.000Z" }),
    makeItem(list.id, { groupId: anna.id, status: "done", doneAt: "2026-03-01T10:00:00.000Z" }),
    makeItem(list.id, { status: "busy" }),
  ];

  test("all keeps everything, busy counts as open", () => {
    const { open, done } = splitWishes(items, FILTER_ALL);
    expect(open).toHaveLength(3);
    expect(done).toHaveLength(2);
  });

  test("done are newest first", () => {
    expect(splitWishes(items, FILTER_ALL).done[0].doneAt).toBe("2026-03-01T10:00:00.000Z");
  });

  test("person and none filters", () => {
    expect(splitWishes(items, anna.id).open).toHaveLength(1);
    expect(splitWishes(items, FILTER_NONE).open).toHaveLength(2);
    expect(openCount(items, anna.id)).toBe(1);
  });
});

describe("effectiveFilter", () => {
  test("falls back to all when the person is gone", () => {
    expect(effectiveFilter(anna.id, [anna])).toBe(anna.id);
    expect(effectiveFilter(anna.id, [])).toBe(FILTER_ALL);
    expect(effectiveFilter(FILTER_NONE, [])).toBe(FILTER_ALL);
    expect(effectiveFilter(FILTER_NONE, [anna])).toBe(FILTER_NONE);
  });
});

describe("totals", () => {
  test("sums ranges and counts unpriced", () => {
    const total = totalOf([
      makeItem(list.id, { priceCents: 1000, priceMaxCents: 2000 }),
      makeItem(list.id, { priceCents: 500 }),
      makeItem(list.id),
    ]);
    expect(total).toEqual({ min: 1500, max: 2500, unpriced: 1 });
  });

  test("rounds to whole euros", () => {
    expect(toEuros(1249)).toBe(12);
    expect(toEuros(1250)).toBe(13);
  });
});

describe("euroDigits", () => {
  test("keys by place and marks thousand separators", () => {
    const digits = euroDigits(12345);
    expect(digits.map((d) => d.digit)).toEqual([1, 2, 3, 4, 5]);
    expect(digits.map((d) => d.key)).toEqual([4, 3, 2, 1, 0]);
    expect(digits.filter((d) => d.separator).map((d) => d.key)).toEqual([3]);
  });

  test("zero and small values", () => {
    expect(euroDigits(0)).toEqual([{ key: 0, digit: 0, separator: false }]);
    expect(euroDigits(999).some((d) => d.separator)).toBe(false);
  });
});
