import { describe, expect, it } from "bun:test";
import { DEFAULT_COVER, parseCover, serializeCover } from "./cover-settings";

describe("cover settings", () => {
  it("falls back to the default for missing or broken data", () => {
    for (const saved of [null, "", "not json", "null", "3", "{}"]) expect(parseCover(saved)).toEqual(DEFAULT_COVER);
  });

  it("keeps only the photo of the old full-page background", () => {
    const old = JSON.stringify({ blur: 5, brightness: 80, bgImage: "data:image/png;base64,x" });
    expect(parseCover(old)).toEqual({ ...DEFAULT_COVER, image: "data:image/png;base64,x" });
    expect(parseCover(JSON.stringify({ bgImage: "none" })).image).toBe("none");
  });

  it("round-trips and rejects values out of range", () => {
    const cover = { image: "none", blur: 12, brightness: 60 };
    expect(parseCover(serializeCover(cover))).toEqual(cover);
    expect(parseCover(serializeCover({ image: "none", blur: 500, brightness: -1 }))).toEqual({ ...DEFAULT_COVER, image: "none" });
  });
});
