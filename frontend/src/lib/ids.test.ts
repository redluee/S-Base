import { describe, expect, it } from "bun:test";
import { newId, UUID_PATTERN, uuidFromBytes } from "./ids";

describe("newId", () => {
  it("makes unique, backend-valid ids", () => {
    const ids = new Set(Array.from({ length: 50 }, newId));
    expect(ids.size).toBe(50);
    for (const id of ids) expect(UUID_PATTERN.test(id)).toBe(true);
  });

  it("builds a v4 uuid from raw bytes (insecure-context fallback)", () => {
    const id = uuidFromBytes(new Uint8Array(16).fill(255));
    expect(id).toBe("ffffffff-ffff-4fff-bfff-ffffffffffff");
    expect(UUID_PATTERN.test(id)).toBe(true);
  });

  it("falls back to getRandomValues when randomUUID is missing", () => {
    const original = Object.getOwnPropertyDescriptor(globalThis, "crypto");
    Object.defineProperty(globalThis, "crypto", {
      configurable: true,
      value: { getRandomValues: (a: Uint8Array) => a.fill(7) },
    });
    try {
      expect(newId()).toBe("07070707-0707-4707-8707-070707070707");
    } finally {
      if (original) Object.defineProperty(globalThis, "crypto", original);
    }
  });
});
