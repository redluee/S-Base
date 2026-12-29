import { describe, expect, it } from "bun:test";
import { countdown, formatBytes, normalizeServerAddress, pairingUri } from "./pairing";

describe("pairing", () => {
  it("builds the URI the app scans", () => {
    expect(pairingUri("https://photos.example.test", "AB12CD34")).toBe(
      "sbasefoto://pair?url=https%3A%2F%2Fphotos.example.test&code=AB12CD34",
    );
  });

  it("turns a typed address into an origin", () => {
    expect(normalizeServerAddress("100.64.0.1:3000/x")).toBe("http://100.64.0.1:3000");
    expect(normalizeServerAddress("server.example.test")).toBe("https://server.example.test");
    expect(normalizeServerAddress("http://server:3000/")).toBe("http://server:3000");
    expect(normalizeServerAddress("  ")).toBeNull();
  });

  it("counts down without going negative", () => {
    const at = "2026-01-01T10:10:00.000Z";
    expect(countdown(at, Date.parse("2026-01-01T10:00:55.000Z"))).toBe("9:05");
    expect(countdown(at, Date.parse("2026-01-01T11:00:00.000Z"))).toBe("0:00");
  });

  it("formats sizes", () => {
    expect([formatBytes(0), formatBytes(1500), formatBytes(2_000_000_000_000)]).toEqual(["0 B", "1,5 kB", "2 TB"]);
  });
});
