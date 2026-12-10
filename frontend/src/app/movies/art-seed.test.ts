import { describe, expect, it } from "bun:test";
import { ART_PALETTES, ART_SHAPES, artSeed, hashString } from "./art-seed";

describe("artSeed", () => {
  it("is deterministic per tconst", () => {
    expect(artSeed("tt0111161")).toEqual(artSeed("tt0111161"));
    expect(hashString("tt0111161")).toBe(hashString("tt0111161"));
  });

  it("returns a 32-bit unsigned hash", () => {
    for (const value of ["", "tt0000001", "tt99999999", "x".repeat(200)]) {
      const hash = hashString(value);
      expect(Number.isInteger(hash)).toBe(true);
      expect(hash).toBeGreaterThanOrEqual(0);
      expect(hash).toBeLessThan(2 ** 32);
    }
  });

  it("spreads movies over every palette, shape and side", () => {
    const seeds = Array.from({ length: 300 }, (_, index) => artSeed(`tt${String(index + 1).padStart(7, "0")}`));
    expect(new Set(seeds.map((seed) => seed.palette)).size).toBe(ART_PALETTES.length);
    expect(new Set(seeds.map((seed) => seed.shape)).size).toBe(ART_SHAPES.length);
    expect(new Set(seeds.map((seed) => seed.mirrored)).size).toBe(2);
  });

  it("gives neighbouring ids different art often enough", () => {
    const pairs = Array.from({ length: 100 }, (_, index) => [
      artSeed(`tt${String(index * 2 + 1).padStart(7, "0")}`),
      artSeed(`tt${String(index * 2 + 2).padStart(7, "0")}`),
    ]);
    const different = pairs.filter(([a, b]) => a.palette !== b.palette || a.shape !== b.shape).length;
    expect(different).toBeGreaterThan(70);
  });
});
