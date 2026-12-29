import { expect, test } from "bun:test";
import { createTurns } from "./in-turn";

test("work on one id waits for earlier work on it, also when that failed", async () => {
  const inTurn = createTurns();
  const log: string[] = [];
  const step = (name: string, ms: number, fails = false) => async () => {
    log.push(`start ${name}`);
    await Bun.sleep(ms);
    log.push(`end ${name}`);
    if (fails) throw new Error(name);
    return name;
  };
  const first = inTurn([1, 2], step("a", 4, true));
  const second = inTurn([2], step("b", 0));
  const other = inTurn([3], step("c", 0));
  await expect(first).rejects.toThrow("a");
  expect(await second).toBe("b");
  expect(await other).toBe("c");
  expect(log).toEqual(["start a", "start c", "end c", "end a", "start b", "end b"]);
});

test("work that has nothing to wait for starts right away", () => {
  let started = false;
  void createTurns()([1], async () => {
    started = true;
  });
  expect(started).toBe(true);
});
