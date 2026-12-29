import { afterEach, expect, test } from "bun:test";
import { oneTabAtATime } from "./one-tab";

type Request = (name: string, options: { signal: AbortSignal }, work: () => Promise<unknown>) => Promise<unknown>;

function withLocks(request: Request | undefined) {
  Object.defineProperty(navigator, "locks", { configurable: true, value: request && { request } });
}

afterEach(() => withLocks(undefined));

test("works without the lock where the browser has none", async () => {
  withLocks(undefined);
  expect(await oneTabAtATime("x", async () => "done")).toBe("done");
});

test("works inside the lock, and an error of the work itself does not run it twice", async () => {
  let runs = 0;
  withLocks((_name, _options, work) => work());
  const work = async () => {
    runs += 1;
    throw new Error("broken");
  };
  await expect(oneTabAtATime("x", work)).rejects.toThrow("broken");
  expect(runs).toBe(1);
});

test("goes on without the lock when a sleeping tab does not give it back", async () => {
  withLocks(
    (_name, { signal }) =>
      new Promise((_resolve, reject) => signal.addEventListener("abort", () => reject(signal.reason))),
  );
  expect(await oneTabAtATime("x", async () => "done", 5)).toBe("done");
});
