import { describe, expect, it } from "bun:test";
import { amountTexts, matchesSearch } from "./search";

describe("matchesSearch", () => {
  it("finds every word in any of the texts, without accents or capitals", () => {
    expect(matchesSearch("cafe utrecht", ["Café De Hoek", null, "Utrecht"])).toBe(true);
    expect(matchesSearch("cafe zwolle", ["Café De Hoek", "Utrecht"])).toBe(false);
  });

  it("finds everything while nothing is typed", () => {
    expect(matchesSearch("  ", [null])).toBe(true);
  });

  it("finds an amount with a comma or a dot", () => {
    expect(matchesSearch("1210,5", amountTexts(1210.5))).toBe(true);
    expect(matchesSearch("1210.50", amountTexts(1210.5))).toBe(true);
  });

  it("finds an amount the way the screen shows it", () => {
    for (const query of ["1.210,50", "€ 1.210,50", "€1.210,50"]) expect(matchesSearch(query, amountTexts(1210.5))).toBe(true);
  });
});
