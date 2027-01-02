import { describe, expect, it } from "bun:test";
import { DEFAULT_APPEARANCE } from "@backend/shared/appearance";
import { appearanceCss } from "./appearance-css";

const block = (css: string, scheme: string) => css.split("\n").find((line) => line.startsWith(`[data-theme="${scheme}"]{`))!;

describe("appearanceCss", () => {
  it("keeps the standard look: green controls and a colour per module", () => {
    const dark = block(appearanceCss(DEFAULT_APPEARANCE), "dark");
    expect(dark).toContain("--accent-finance:#00e3a4;");
    expect(dark).toContain("--module-finance:#1dcef8;");
    expect(dark).toContain("--badge-finance:#1dcef8;--badge-ink-finance:#09090b");
  });

  it("uses the colour of a module inside it and wherever it is named, and the general one in the others", () => {
    const dark = block(appearanceCss({ theme: "dark", accents: { app: "#fe97b0", finance: "#fea06e" } }), "dark");
    expect(dark).toContain("--accent-app:#fe97b0;");
    expect(dark).toContain("--accent-todo:#fe97b0;");
    expect(dark).toContain("--accent-finance:#fea06e;");
    expect(dark).toContain("--module-finance:#fea06e;");
    expect(dark).toContain("--module-todo:#00e3a4;");
  });

  it("keeps a badge in the picked colour on light, with ink that can be read on it", () => {
    const light = block(appearanceCss({ theme: "light", accents: { finance: "#1e3a8a", todo: "#ffff00" } }), "light");
    expect(light).toContain("--badge-finance:#1e3a8a;--badge-ink-finance:#ffffff");
    expect(light).toContain("--badge-todo:#ffff00;--badge-ink-todo:#09090b");
    expect(light).toContain("--accent-todo:#6b6c06;");
  });
});
