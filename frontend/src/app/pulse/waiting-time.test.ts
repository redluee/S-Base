import { expect, test } from "bun:test";
import { waitingTime } from "./waiting-time";

test("writes the time until the shutdown in hours and minutes", () => {
  expect(waitingTime(0)).toBe("0 min");
  expect(waitingTime(59)).toBe("59 min");
  expect(waitingTime(60)).toBe("1 uur");
  expect(waitingTime(1255)).toBe("20 uur en 55 min");
});
