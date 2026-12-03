import { describe, expect, it } from "bun:test";
import { NAVIGATION_PROGRESS_CEILING, startsClientNavigation, trickle } from "./navigation-progress";

const plainClick = { button: 0, metaKey: false, ctrlKey: false, shiftKey: false, altKey: false };
const anchor = (href: string, extra: Partial<{ target: string; download: boolean }> = {}) => ({
  href,
  target: "",
  download: false,
  ...extra,
});
const here = "https://app.test/workouts";

describe("startsClientNavigation", () => {
  it("starts for a plain click on an internal link to another page", () => {
    expect(startsClientNavigation(plainClick, anchor("/workouts/exercises"), here)).toBe(true);
    expect(startsClientNavigation(plainClick, anchor("https://app.test/workouts/t/3"), here)).toBe(true);
  });

  it("starts when only the query changes", () => {
    expect(startsClientNavigation(plainClick, anchor("/workouts?tab=history"), here)).toBe(true);
  });

  it("ignores links to the current page or only another hash", () => {
    expect(startsClientNavigation(plainClick, anchor("/workouts"), here)).toBe(false);
    expect(startsClientNavigation(plainClick, anchor("#records"), here)).toBe(false);
  });

  it("ignores modified and non-primary clicks", () => {
    for (const key of ["metaKey", "ctrlKey", "shiftKey", "altKey"] as const) {
      expect(startsClientNavigation({ ...plainClick, [key]: true }, anchor("/recipes"), here)).toBe(false);
    }
    expect(startsClientNavigation({ ...plainClick, button: 1 }, anchor("/recipes"), here)).toBe(false);
  });

  it("ignores new tabs, downloads, other origins and other protocols", () => {
    expect(startsClientNavigation(plainClick, anchor("/recipes", { target: "_blank" }), here)).toBe(false);
    expect(startsClientNavigation(plainClick, anchor("/recipes", { target: "_self" }), here)).toBe(true);
    expect(startsClientNavigation(plainClick, anchor("/export.pdf", { download: true }), here)).toBe(false);
    expect(startsClientNavigation(plainClick, anchor("https://elsewhere.test/"), here)).toBe(false);
    expect(startsClientNavigation(plainClick, anchor("mailto:someone@example.com"), here)).toBe(false);
  });
});

describe("trickle", () => {
  it("creeps towards the ceiling without reaching completion", () => {
    let progress = 0.08;
    for (let i = 0; i < 500; i++) {
      const next = trickle(progress);
      expect(next).toBeGreaterThanOrEqual(progress);
      progress = next;
    }
    expect(progress).toBe(NAVIGATION_PROGRESS_CEILING);
    expect(progress).toBeLessThan(1);
  });
});
