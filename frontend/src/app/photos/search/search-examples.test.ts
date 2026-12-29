import { describe, expect, it } from "bun:test";
import { searchHref, withColor } from "./search-examples";

describe("search", () => {
  it("swaps the colour and keeps the other words", () => {
    expect(withColor("blauwe auto blauw", "rood")).toBe("rood blauwe auto");
    expect(withColor("", "geel")).toBe("geel");
  });

  it("encodes the query", () => {
    expect(searchHref(" hond & kat ")).toBe("/photos/search?q=hond%20%26%20kat");
  });
});
