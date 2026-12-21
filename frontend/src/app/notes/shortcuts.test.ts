import { describe, expect, test } from "bun:test";
import { isTypingTarget, mapShortcut, shortcutKey } from "./shortcuts";

describe("mapShortcut", () => {
  test("n opens capture", () => {
    expect(mapShortcut({ key: "n" })).toEqual({ kind: "screen", screen: "capture" });
  });
  test("digits switch screens in nav order", () => {
    expect(mapShortcut({ key: "2" })).toEqual({ kind: "screen", screen: "timeline" });
    expect(mapShortcut({ key: "5" })).toEqual({ kind: "screen", screen: "day" });
    expect(mapShortcut({ key: "6" })).toBeNull();
    expect(mapShortcut({ key: "0" })).toBeNull();
  });
  test("? toggles hints", () => {
    expect(mapShortcut({ key: "?" })).toEqual({ kind: "toggleHints" });
  });
  test("ignores typing targets and modifiers", () => {
    expect(mapShortcut({ key: "n", target: { tagName: "TEXTAREA" } })).toBeNull();
    expect(mapShortcut({ key: "1", target: { tagName: "input" } })).toBeNull();
    expect(mapShortcut({ key: "1", target: { tagName: "DIV", isContentEditable: true } })).toBeNull();
    expect(mapShortcut({ key: "n", ctrlKey: true })).toBeNull();
    expect(mapShortcut({ key: "n", metaKey: true })).toBeNull();
  });
  test("helpers", () => {
    expect(isTypingTarget(null)).toBe(false);
    expect(shortcutKey("next")).toBe("3");
  });
});
