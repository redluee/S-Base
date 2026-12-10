import { describe, expect, it } from "bun:test";
import {
  formatRuntime,
  isMovieGenre,
  isStatsPeriod,
  isValidNote,
  isValidRating,
  isValidTconst,
  isValidWatchDate,
  isWatchlistSort,
  MOVIE_GENRES,
  MOVIE_NOTE_MAX,
  movieDecade,
  tmdbImageUrl,
} from "./movies";

describe("movie shared rules", () => {
  it("accepts integer ratings from 1 to 5 only", () => {
    expect([1, 2, 3, 4, 5].every(isValidRating)).toBe(true);
    for (const value of [0, 6, 2.5, "3", null, undefined, Number.NaN]) expect(isValidRating(value)).toBe(false);
  });

  it("validates IMDb title ids", () => {
    expect(isValidTconst("tt0111161")).toBe(true);
    expect(isValidTconst("tt10872600")).toBe(true);
    expect(isValidTconst("tt123456789")).toBe(true);
    for (const value of ["tt123456", "tt1234567890", "nm0000001", "TT0111161", " tt0111161", 111161]) {
      expect(isValidTconst(value)).toBe(false);
    }
  });

  it("knows the sort and period vocabularies", () => {
    expect(isWatchlistSort("match")).toBe(true);
    expect(isWatchlistSort("title")).toBe(false);
    expect(isStatsPeriod("year")).toBe(true);
    expect(isStatsPeriod("month")).toBe(false);
  });

  it("knows the 28 IMDb genres", () => {
    expect(MOVIE_GENRES).toHaveLength(28);
    expect(new Set(MOVIE_GENRES).size).toBe(28);
    expect(isMovieGenre("Sci-Fi")).toBe(true);
    expect(isMovieGenre("Film-Noir")).toBe(true);
    for (const value of ["sci-fi", "Drama ", "", "Nope", 1, null]) expect(isMovieGenre(value)).toBe(false);
  });

  it("rejects future watch dates and dates before 1888", () => {
    expect(isValidWatchDate("2026-12-10", "2026-12-10")).toBe(true);
    expect(isValidWatchDate("1888-01-01", "2026-12-10")).toBe(true);
    expect(isValidWatchDate("2026-12-11", "2026-12-10")).toBe(false);
    expect(isValidWatchDate("1887-12-31", "2026-12-10")).toBe(false);
    expect(isValidWatchDate("2026-02-30", "2026-12-10")).toBe(false);
    expect(isValidWatchDate(null, "2026-12-10")).toBe(false);
  });

  it("limits notes to the maximum length", () => {
    expect(isValidNote("x".repeat(MOVIE_NOTE_MAX))).toBe(true);
    expect(isValidNote("x".repeat(MOVIE_NOTE_MAX + 1))).toBe(false);
  });

  it("builds TMDB image urls", () => {
    expect(tmdbImageUrl("/abc.jpg", "w780")).toBe("https://image.tmdb.org/t/p/w780/abc.jpg");
    expect(tmdbImageUrl("abc.jpg", "w342")).toBe("https://image.tmdb.org/t/p/w342/abc.jpg");
    expect(tmdbImageUrl(null, "w1280")).toBeNull();
    expect(tmdbImageUrl("", "w1280")).toBeNull();
  });

  it("formats runtimes in Dutch hours and minutes", () => {
    expect(formatRuntime(124)).toBe("2u 4m");
    expect(formatRuntime(120)).toBe("2u");
    expect(formatRuntime(45)).toBe("45m");
    expect(formatRuntime(null)).toBe("");
    expect(formatRuntime(0)).toBe("");
  });

  it("derives the decade of a year", () => {
    expect(movieDecade(1994)).toBe(1990);
    expect(movieDecade(2000)).toBe(2000);
  });
});
