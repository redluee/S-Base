import { describe, expect, it } from "bun:test";
import { isIOS } from "./platform";
import { takesMove } from "./scroll-lock";

const area = { scrollTop: 0, scrollHeight: 400, clientHeight: 400, scrollWidth: 300, clientWidth: 300 };

describe("takesMove", () => {
  it("leaves nothing to a list that fits", () => {
    expect(takesMove(area, 0, -20)).toBe(false);
    expect(takesMove(area, 0, 20)).toBe(false);
  });

  it("scrolls a long list, but not past its ends", () => {
    const long = { ...area, scrollHeight: 900 };
    expect(takesMove(long, 0, -20)).toBe(true);
    expect(takesMove(long, 0, 20)).toBe(false);
    expect(takesMove({ ...long, scrollTop: 500 }, 0, -20)).toBe(false);
    expect(takesMove({ ...long, scrollTop: 500 }, 0, 20)).toBe(true);
  });

  it("lets a row of chips scroll sideways only", () => {
    const row = { ...area, scrollWidth: 800 };
    expect(takesMove(row, -20, 3)).toBe(true);
    expect(takesMove(row, 3, -20)).toBe(false);
  });
});

describe("isIOS", () => {
  it("recognises an iPhone and an iPad that calls itself a Mac", () => {
    expect(isIOS({ userAgent: "Mozilla/5.0 (iPhone; CPU iPhone OS 18_7 like Mac OS X)", maxTouchPoints: 5 })).toBe(true);
    expect(isIOS({ userAgent: "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)", maxTouchPoints: 5 })).toBe(true);
    expect(isIOS({ userAgent: "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)", maxTouchPoints: 0 })).toBe(false);
    expect(isIOS({ userAgent: "Mozilla/5.0 (Linux; Android 15; Pixel 9)", maxTouchPoints: 5 })).toBe(false);
  });
});
