import { describe, expect, it } from "bun:test";
import type { FinanceBreakdownGroup } from "@backend/types/finance";
import { breakdownItems, filterBreakdownItems, formatIban, sharePercent } from "./finance-breakdown";

const group = (name: string, totalCents: number, iban: string | null = null, count = 1): FinanceBreakdownGroup => ({
  key: name,
  name,
  iban,
  totalCents,
  count,
  lastDate: "2025-01-01",
  transactions: [],
});

describe("Finance breakdown helpers", () => {
  it("expresses shares without misleading zeroes or overflow", () => {
    expect(sharePercent(50, 200)).toBe("25%");
    expect(sharePercent(1, 1000)).toBe("<1%");
    expect(sharePercent(0, 100)).toBe("0%");
    expect(sharePercent(10, 0)).toBe("0%");
  });
  it("ranks items from most to least with bars relative to the largest", () => {
    const items = breakdownItems([group("Small", 100), group("Large", 400), group("Zero", 0), group("Tiny", 1)], 501);
    expect(items.map((item) => item.name)).toEqual(["Large", "Small", "Tiny"]);
    expect(items.map((item) => item.rank)).toEqual(["01", "02", "03"]);
    expect(items[0].width).toBe(100);
    expect(items[1].width).toBe(25);
    expect(items[2].width).toBe(2);
    expect(items[0].share).toBe("80%");
  });
  it("pads ranks to two digits and keeps ten and beyond as is", () => {
    const items = breakdownItems(Array.from({ length: 11 }, (_, index) => group(`G${index}`, 100 - index)), 1000);
    expect(items[9].rank).toBe("10");
    expect(items[10].rank).toBe("11");
  });
  it("groups IBANs by four and keeps other identifiers compact", () => {
    expect(formatIban("nl91abna0417164300")).toBe("NL91 ABNA 0417 1643 00");
    expect(formatIban("12 345")).toBe("12345");
    expect(formatIban(null)).toBe("");
  });
  it("carries IBAN and payment count and searches name and IBAN", () => {
    const items = breakdownItems([group("Albert Heijn", 900, "NL91ABNA0417164300", 4), group("Huur", 50000)], 50900);
    expect(items[1]).toMatchObject({ name: "Albert Heijn", iban: "NL91 ABNA 0417 1643 00", count: 4 });
    expect(filterBreakdownItems(items, "heijn").map((item) => item.name)).toEqual(["Albert Heijn"]);
    expect(filterBreakdownItems(items, "abna0417").map((item) => item.name)).toEqual(["Albert Heijn"]);
    expect(filterBreakdownItems(items, "abna 0417").map((item) => item.name)).toEqual(["Albert Heijn"]);
    expect(filterBreakdownItems(items, "  ")).toHaveLength(2);
    expect(filterBreakdownItems(items, "xyz")).toEqual([]);
  });
});
