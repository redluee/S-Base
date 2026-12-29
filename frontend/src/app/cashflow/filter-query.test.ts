import { describe, expect, it } from "bun:test";
import { filterQuery, readFilters } from "./filter-query";

const DEFAULTS = { q: "", status: "", sortBy: "date" };

describe("filters in the address", () => {
  it("writes only what differs from the defaults and reads it back", () => {
    const filters = { q: "café & co", status: "open", sortBy: "date" };
    expect(filterQuery(filters, DEFAULTS)).toBe("q=caf%C3%A9+%26+co&status=open");
    expect(readFilters(filterQuery(filters, DEFAULTS), DEFAULTS)).toEqual(filters);
    expect(filterQuery(DEFAULTS, DEFAULTS)).toBe("");
  });

  it("ignores what it does not know", () => {
    expect(readFilters("status=paid&foo=bar", DEFAULTS)).toEqual({ q: "", status: "paid", sortBy: "date" });
  });
});
