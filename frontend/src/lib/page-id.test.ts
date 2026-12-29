import { describe, expect, it } from "bun:test";
import { pageId } from "./page-id";

describe("pageId", () => {
  it("reads a record id and sends everything else to the not-found page", () => {
    expect(pageId("12")).toBe(12);
    for (const value of ["", "0", "abc", "1.5", "-3", "1e3", " 1", "99999999999999999999"]) {
      expect(() => pageId(value)).toThrow("NEXT_HTTP_ERROR_FALLBACK;404");
    }
  });
});
