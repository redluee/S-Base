import { describe, expect, it } from "bun:test";
import { join } from "node:path";
import { Glob } from "bun";
import { t } from "./lang";

describe("t()", () => {
  it("fills every occurrence of a placeholder and leaves unknown keys as they are", () => {
    expect(t("NonExistentKey {x} and {x}", { x: "1" })).toBe("NonExistentKey 1 and 1");
    expect(t("NonExistentKey123")).toBe("NonExistentKey123");
  });

  it("does not treat replacement values as regex patterns", () => {
    expect(t("Value: {v}", { v: "$&$1" })).toBe("Value: $&$1");
  });
});

describe("error and text keys", () => {
  const root = join(import.meta.dir, "../../..");
  // Thrown by the import command on the server, never shown in the app.
  const commandOnly = /^movies\.import/;

  async function usedKeys(pattern: string, key: RegExp): Promise<string[]> {
    const found = new Set<string>();
    for await (const path of new Glob(pattern).scan(root)) {
      if (path.includes(".test.") || path.includes("-lang.ts")) continue;
      for (const match of (await Bun.file(join(root, path)).text()).matchAll(key)) found.add(match[1]);
    }
    return [...found].filter((name) => !commandOnly.test(name)).sort();
  }

  it("have a translation when the frontend uses them", async () => {
    const keys = await usedKeys("frontend/src/**/*.{ts,tsx}", /\bt\(\s*"([a-z]+(?:\.[a-zA-Z0-9]+)+)"/g);
    expect(keys.length).toBeGreaterThan(500);
    expect(keys.filter((key) => t(key) === key)).toEqual([]);
  });

  it("have a translation when the backend answers with them", async () => {
    const thrown = /(?:Error|orNotFound)\([^;]*?"([a-z]+(?:\.[a-zA-Z0-9]+)+)"/g;
    const keys = await usedKeys("backend/src/**/*.ts", thrown);
    expect(keys.length).toBeGreaterThan(100);
    expect(keys.filter((key) => t(key) === key)).toEqual([]);
  });
});
