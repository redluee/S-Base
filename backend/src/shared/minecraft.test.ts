import { describe, expect, it } from "bun:test";
import { cleanTypedSlug, isValidSlug, SLUG_MAX_LENGTH, SLUG_PATTERN, toServerSlug } from "./minecraft";

describe("toServerSlug", () => {
  it("makes a tidy id of a server name", () => {
    expect(toServerSlug("Mijn Wereld")).toBe("mijn-wereld");
    expect(toServerSlug("  Mijn  Wereld!  ")).toBe("mijn-wereld");
    expect(toServerSlug("Café Één")).toBe("cafe-een");
    expect(toServerSlug("my_server--1.21")).toBe("my-server-1-21");
    expect(toServerSlug("!!!")).toBe("");
  });

  it("stays within the limit without ending on a dash", () => {
    const slug = toServerSlug(`${"a".repeat(SLUG_MAX_LENGTH - 1)} en meer`);
    expect(slug).toBe("a".repeat(SLUG_MAX_LENGTH - 1));
    expect(isValidSlug(slug)).toBe(true);
  });
});

describe("SLUG_PATTERN", () => {
  it("works in the pattern attribute of a field, which browsers read with the v flag", () => {
    const pattern = new RegExp(SLUG_PATTERN, "v");
    expect(["my-server", "abc", "ab", "Hoofd", "a b c"].map((slug) => pattern.test(slug))).toEqual([
      true,
      true,
      false,
      false,
      false,
    ]);
  });
});

describe("cleanTypedSlug", () => {
  it("lets a dash be typed at the end and drops what is not allowed", () => {
    expect(cleanTypedSlug("Mijn-")).toBe("mijn-");
    expect(cleanTypedSlug("mijn server!")).toBe("mijnserver");
  });
});
