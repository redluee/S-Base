import { describe, expect, test } from "bun:test";
import { resolvePrice } from "./wishlist-price";

describe("resolvePrice", () => {
  test("single price", () => {
    expect(resolvePrice("45", "")).toEqual({ ok: true, priceCents: 4500, priceMaxCents: null });
    expect(resolvePrice("€ 12,50", "")).toEqual({ ok: true, priceCents: 1250, priceMaxCents: null });
  });
  test("range, swapped when reversed, equal collapses", () => {
    expect(resolvePrice("30", "80")).toEqual({ ok: true, priceCents: 3000, priceMaxCents: 8000 });
    expect(resolvePrice("80", "30")).toEqual({ ok: true, priceCents: 3000, priceMaxCents: 8000 });
    expect(resolvePrice("30", "30")).toEqual({ ok: true, priceCents: 3000, priceMaxCents: null });
  });
  test("empty clears both, even a stray max", () => {
    expect(resolvePrice("", "")).toEqual({ ok: true, priceCents: null, priceMaxCents: null });
    expect(resolvePrice("", "50")).toEqual({ ok: true, priceCents: null, priceMaxCents: null });
  });
  test("invalid text names the field", () => {
    expect(resolvePrice("abc", "")).toEqual({ ok: false, field: "min" });
    expect(resolvePrice("10", "x1")).toEqual({ ok: false, field: "max" });
  });
});
