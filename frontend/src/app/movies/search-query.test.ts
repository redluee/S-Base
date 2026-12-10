import { describe, expect, it } from "bun:test";
import { SEARCH_QUERY_MAX } from "@backend/shared/movies";
import { searchQuery } from "./search-query";

describe("searchQuery", () => {
  it("trims and collapses whitespace", () => {
    expect(searchQuery("  perfect   days ")).toBe("perfect days");
    expect(searchQuery("   ")).toBe("");
  });

  it("caps the length at the backend limit", () => {
    expect(searchQuery("a".repeat(150))).toHaveLength(SEARCH_QUERY_MAX);
  });
});
