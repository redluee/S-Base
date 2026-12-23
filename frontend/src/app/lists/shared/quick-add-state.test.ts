import { describe, expect, it } from "bun:test";
import { defaultParser, needsPreview, parseLines, pastedLines } from "./quick-add-state";

describe("defaultParser", () => {
  it("parses wishes, quotes, links and plain lines", () => {
    expect(defaultParser({ kind: "wishlist", style: null })("Lamp €20")).toMatchObject({ title: "Lamp", priceCents: 2000 });
    expect(defaultParser({ kind: "collection", style: "quotes" })('"Hallo" - Wie')).toEqual({ title: "Hallo", author: "Wie" });
    expect(defaultParser({ kind: "collection", style: "links" })("winkel.nl/a")).toEqual({
      title: "https://winkel.nl/a",
      url: "https://winkel.nl/a",
    });
    expect(defaultParser({ kind: "checklist", style: null })("  Ramen   dicht ")).toEqual({ title: "Ramen dicht" });
  });
});

describe("pasting", () => {
  it("only reports several non-empty lines", () => {
    expect(pastedLines("een")).toBeNull();
    expect(pastedLines("een\n\n")).toBeNull();
    expect(pastedLines("een\ntwee\n\ndrie")).toEqual(["een", "twee", "drie"]);
  });

  it("drops lines that parse to an empty title", () => {
    const parse = defaultParser({ kind: "checklist", style: null });
    expect(parseLines(["a", " ", "b"], parse)).toHaveLength(2);
  });
});

describe("needsPreview", () => {
  const wish = { kind: "wishlist", style: null } as const;
  it("asks for a preview for bare links and unpriced wish links", () => {
    expect(needsPreview(wish, { url: "https://a.nl/x", title: "https://a.nl/x", priceCents: null })).toBe(true);
    expect(needsPreview(wish, { url: "https://a.nl/x", title: "Lamp", priceCents: null })).toBe(true);
    expect(needsPreview(wish, { url: "https://a.nl/x", title: "Lamp", priceCents: 100 })).toBe(false);
    expect(needsPreview(wish, { url: null, title: "Lamp", priceCents: null })).toBe(false);
    expect(needsPreview({ kind: "collection", style: "links" }, { url: "https://a.nl", title: "Titel", priceCents: null })).toBe(false);
  });
});
