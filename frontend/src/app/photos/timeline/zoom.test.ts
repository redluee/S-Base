import { describe, expect, test } from "bun:test";
import { positionUrl, readPosition } from "./zoom";

describe("timeline position", () => {
  test("reads and writes the url", () => {
    expect(readPosition({})).toEqual({ zoom: "moments", month: null });
    expect(readPosition({ zoom: "all", month: "2026-07" })).toEqual({ zoom: "all", month: "2026-07" });
    expect(readPosition({ zoom: "years", month: "2026-07" }).month).toBeNull();
    expect(positionUrl({ zoom: "all", month: "2026-07" })).toBe("/photos?zoom=all&month=2026-07");
    expect(positionUrl({ zoom: "moments", month: null })).toBe("/photos");
  });
});
