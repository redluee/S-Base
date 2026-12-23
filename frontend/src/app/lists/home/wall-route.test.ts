import { describe, expect, it } from "bun:test";
import { listHref, listIdFromSearch } from "./wall-route";

describe("list route", () => {
  it("reads the list id from the query", () => {
    expect(listIdFromSearch("?list=0f8fad5b-d9cb-469f-a165-70867728950e")).toBe("0f8fad5b-d9cb-469f-a165-70867728950e");
    expect(listIdFromSearch("")).toBeNull();
    expect(listIdFromSearch("?list=<script>")).toBeNull();
  });

  it("builds hrefs", () => {
    expect(listHref(null)).toBe("/lists");
    expect(listHref("abc12345")).toBe("/lists?list=abc12345");
  });
});
