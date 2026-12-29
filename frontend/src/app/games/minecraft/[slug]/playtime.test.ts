import { expect, it } from "bun:test";
import { formatPlaytime } from "./playtime";

it.each([
  [null, "< 1 min"],
  [-5, "< 1 min"],
  [59, "< 1 min"],
  [60, "1 min"],
  [3599, "59 min"],
  [3660, "1u 1m"],
  [90_000, "25u 0m"],
])("formats %p seconds as %p", (seconds, text) => {
  expect(formatPlaytime(seconds)).toBe(text);
});
