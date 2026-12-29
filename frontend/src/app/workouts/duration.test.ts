import { describe, expect, it } from "bun:test";
import { formatClock, formatClockInput, formatMinutesSeconds, parseClock, shiftClockDigits, typeClock } from "./duration";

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

  it("replaces the time of a field that was just opened and adds to it after that", () => {
    const type = (shown: string, digits: string) =>
      [...digits].reduce((value, digit, index) => typeClock(value + digit, value, index === 0), shown);
    expect(type("01:30", "200")).toBe("02:00");
    expect(type("01:30", "0200")).toBe("02:00");
    expect(type("01:30", "45")).toBe("00:45");
    expect(type("1:02:05", "13000")).toBe("1:30:00");
    expect(typeClock("01:3", "01:30", true)).toBe("00:13");
  });

  it("adds typed digits at the end, wherever the cursor is", () => {
    const typeAt = (position: number, shown: string, digits: string) =>
      [...digits].reduce(
        (value, digit, index) =>
          index === 0
            ? typeClock(value.slice(0, position) + digit + value.slice(position), value, true)
            : typeClock(digit + value, value, false),
        shown,
      );
    for (const position of [0, 1, 2, 3, 4, 5]) {
      expect(typeAt(position, "00:00", "130")).toBe("01:30");
      expect(typeAt(position, "01:30", "45")).toBe("00:45");
      expect(typeAt(position, "01:30", "130")).toBe("01:30");
    }
  });

  it("backspace shifts back", () => {
    expect(shiftClockDigits("01:3")).toBe("00:13");
    expect(shiftClockDigits("1:02:0")).toBe("10:20");
    expect(shiftClockDigits("")).toBe("00:00");
  });
});
