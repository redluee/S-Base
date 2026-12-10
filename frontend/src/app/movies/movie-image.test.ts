import { describe, expect, it } from "bun:test";
import { movieImageUrl } from "./movie-image";

describe("movieImageUrl", () => {
  it("prefers the backdrop and falls back to the poster", () => {
    expect(movieImageUrl({ tconst: "tt1", backdropPath: "/b.jpg", posterPath: "/p.jpg" }, "w780")).toBe(
      "https://image.tmdb.org/t/p/w780/b.jpg",
    );
    expect(movieImageUrl({ tconst: "tt1", backdropPath: null, posterPath: "/p.jpg" }, "w342")).toBe(
      "https://image.tmdb.org/t/p/w342/p.jpg",
    );
  });

  it("returns null without any image", () => {
    expect(movieImageUrl({ tconst: "tt1", backdropPath: null, posterPath: null }, "w342")).toBeNull();
  });
});
