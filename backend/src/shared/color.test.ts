import { describe, expect, it } from "bun:test";
import { ACCENT_PRESETS, BRAND_COLOR, IDENTITY_COLORS } from "./appearance";
import { contrast, DARK_INK, inkOn, LIGHT_INK, readableAccent } from "./color";

const AWKWARD = ["#000000", "#ffffff", "#ffff00", "#0000ff", "#ff0000", "#00ff00", "#1e3a8a", "#808080", "#3b0764"];
const COLORS = [...ACCENT_PRESETS, ...Object.values(IDENTITY_COLORS), ...AWKWARD];

describe("accent colours", () => {
  it("measures contrast as WCAG does", () => {
    expect(contrast("#000000", "#ffffff")).toBeCloseTo(21, 5);
    expect(contrast("#777777", "#ffffff")).toBeCloseTo(4.48, 2);
  });

  it("leaves a colour alone that is readable on dark", () => {
    for (const color of [BRAND_COLOR, ...Object.values(IDENTITY_COLORS)])
      expect(readableAccent(color, "dark")).toBe(color);
  });

  it("makes every colour readable as text and under its ink, in both schemes", () => {
    for (const color of COLORS) {
      const dark = readableAccent(color, "dark");
      expect(contrast(dark, "#2e2e31")).toBeGreaterThanOrEqual(4.5);
      expect(contrast(dark, DARK_INK)).toBeGreaterThanOrEqual(4.5);
      const light = readableAccent(color, "light");
      expect(contrast(light, "#e6e9e8")).toBeGreaterThanOrEqual(4.5);
      expect(contrast(light, LIGHT_INK)).toBeGreaterThanOrEqual(4.5);
    }
  });

  it("gives the known values that the Android app is tested with as well", () => {
    const known = ["#00e3a4", "#ffff00", "#1e3a8a", "#fe97b0", "#000000"].map((color) => [
      readableAccent(color, "dark"),
      readableAccent(color, "light"),
    ]);
    expect(known).toMatchInlineSnapshot(`
      [
        [
          "#00e3a4",
          "#007653",
        ],
        [
          "#ffff00",
          "#6b6c06",
        ],
        [
          "#6d93eb",
          "#1e3a8a",
        ],
        [
          "#fe97b0",
          "#a74964",
        ],
        [
          "#959595",
          "#000000",
        ],
      ]
    `);
  });

  it("puts a readable glyph on any badge", () => {
    for (const color of COLORS) expect(contrast(color, inkOn(color))).toBeGreaterThanOrEqual(4.5);
  });
});
