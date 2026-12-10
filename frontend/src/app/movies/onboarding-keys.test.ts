import { describe, expect, it } from "bun:test";
import { onboardingAction } from "./onboarding-keys";

describe("onboardingAction", () => {
  it("rates with the digits 1 to 5", () => {
    for (const rating of [1, 2, 3, 4, 5]) expect(onboardingAction(String(rating))).toEqual({ kind: "rate", rating });
    for (const key of ["0", "6", "9", " "]) expect(onboardingAction(key)).toBeNull();
  });

  it("maps the letter shortcuts, case-insensitively", () => {
    expect(onboardingAction("g")).toEqual({ kind: "seen" });
    expect(onboardingAction("G")).toEqual({ kind: "seen" });
    expect(onboardingAction("n")).toEqual({ kind: "skip" });
    expect(onboardingAction("ArrowRight")).toEqual({ kind: "skip" });
    expect(onboardingAction("X")).toEqual({ kind: "dismiss" });
    expect(onboardingAction("Enter")).toBeNull();
    expect(onboardingAction("Escape")).toBeNull();
  });
});
