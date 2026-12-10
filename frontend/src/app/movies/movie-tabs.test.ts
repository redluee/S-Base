import { describe, expect, it } from "bun:test";
import { movieTabDirection, movieTabHref, parseMovieTab } from "./movie-tabs";

describe("movie tabs", () => {
  it("parses known tabs and falls back to voor-jou", () => {
    expect(parseMovieTab("watchlist")).toBe("watchlist");
    expect(parseMovieTab("gezien")).toBe("gezien");
    expect(parseMovieTab("favorieten")).toBe("favorieten");
    expect(parseMovieTab(null)).toBe("voor-jou");
    expect(parseMovieTab("verborgen")).toBe("voor-jou");
  });

  it("builds hrefs without a query for the default tab", () => {
    expect(movieTabHref("voor-jou")).toBe("/movies");
    expect(movieTabHref("gezien")).toBe("/movies?tab=gezien");
    expect(movieTabHref("favorieten")).toBe("/movies?tab=favorieten");
  });

  it("slides in the direction of the tab order", () => {
    expect(movieTabDirection("voor-jou", "gezien")).toBe(1);
    expect(movieTabDirection("gezien", "watchlist")).toBe(-1);
    expect(movieTabDirection("gezien", "favorieten")).toBe(1);
    expect(movieTabDirection("favorieten", "voor-jou")).toBe(-1);
  });
});
