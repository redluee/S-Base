import { describe, expect, it } from "bun:test";
import { formatClock, formatClockInput, formatMinutesSeconds, parseClock, shiftClockDigits } from "./duration";

describe("workout durations", () => {
  it("round-trips clock input and parses bare seconds", () => {
    for (const seconds of [0, 59, 90, 3599, 3600, 3725, 36610]) expect(parseClock(formatClockInput(seconds))).toBe(seconds);
    expect(parseClock("45")).toBe(45);
    expect(parseClock(" ")).toBeNull();
    expect(parseClock("abc")).toBeNull();
  });

  it("shows hours only when needed and keeps the sign of overtime", () => {
    expect(formatClock(65)).toBe("1:05");
    expect(formatClock(3725)).toBe("1:02:05");
    expect(formatClock(-30)).toBe("-0:30");
    expect(formatClock(null)).toBe("");
    expect(formatMinutesSeconds(125)).toBe("2m 5s");
  });
});

describe("shiftClockDigits", () => {
  it("shifts digits in from the right", () => {
    expect(shiftClockDigits("00:001")).toBe("00:01");
    expect(shiftClockDigits("00:013")).toBe("00:13");
    expect(shiftClockDigits("00:130")).toBe("01:30");
    expect(shiftClockDigits("10:200")).toBe("1:02:00");
    expect(shiftClockDigits("1:02:005")).toBe("10:20:05");
  });

  it("backspace shifts back", () => {
    expect(shiftClockDigits("01:3")).toBe("00:13");
    expect(shiftClockDigits("1:02:0")).toBe("10:20");
    expect(shiftClockDigits("")).toBe("00:00");
  });
});
