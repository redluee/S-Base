import { describe, expect, it } from "bun:test";
import { genreLabel } from "./library-genres";

describe("genreLabel", () => {
  it("translates known IMDb genres and keeps unknown ones", () => {
    expect(genreLabel("Comedy")).toBe("Komedie");
    expect(genreLabel("Sci-Fi")).toBe("Sciencefiction");
    expect(genreLabel("Film-Noir")).toBe("Film-Noir");
  });
});
