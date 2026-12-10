import { describe, expect, it } from "bun:test";
import { formatRuntime } from "@backend/shared/movies";
import { recMeta } from "./rec-meta";

describe("recMeta", () => {
  const movie = { year: 2023, genres: ["Comedy", "Drama"], runtime: 124, directors: ["Wim Wenders"] };

  it("joins year, Dutch genre, runtime and director", () => {
    expect(recMeta(movie)).toBe(`2023 · Komedie · ${formatRuntime(124)} · Wim Wenders`);
  });

  it("leaves the director out on request and skips missing parts", () => {
    expect(recMeta(movie, false)).toBe(`2023 · Komedie · ${formatRuntime(124)}`);
    expect(recMeta({ year: null, genres: [], runtime: null, directors: [] })).toBe("");
  });
});
