import { describe, expect, test } from "bun:test";
import { waitUntilBack } from "./wait-until-back";

function watch(answers: boolean[]) {
  const seen: string[] = [];
  let asked = 0;
  const stop = waitUntilBack({
    isUp: async () => answers[Math.min(asked++, answers.length - 1)],
    everyMs: 1,
    onDown: () => seen.push("down"),
    onUp: (wasDown) => seen.push(wasDown ? "back" : "up"),
  });
  return { seen, stop, asked: () => asked };
}

describe("waitUntilBack", () => {
  test("asks again until the server is back and then stops", async () => {
    const { seen, asked } = watch([false, false, true]);
    await Bun.sleep(30);
    expect(seen).toEqual(["down", "back"]);
    expect(asked()).toBe(3);
  });

  test("says that the server was never away", async () => {
    const { seen } = watch([true]);
    await Bun.sleep(5);
    expect(seen).toEqual(["up"]);
  });

  test("does nothing after it is stopped", async () => {
    const { seen, stop, asked } = watch([false]);
    stop();
    await Bun.sleep(10);
    expect(seen).toEqual([]);
    expect(asked()).toBe(1);
  });
});
