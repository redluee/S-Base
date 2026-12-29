import { expect, test } from "bun:test";
import { isJumpToTop } from "./keep-place";

test("only a long way to the top at once is a jump", () => {
  expect(isJumpToTop(900, 0)).toBe(true);
  expect(isJumpToTop(40, 0)).toBe(false);
  expect(isJumpToTop(900, 300)).toBe(false);
  expect(isJumpToTop(0, 0)).toBe(false);
});
