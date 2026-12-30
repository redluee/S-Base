import { describe, expect, it } from "bun:test";
import { categoryLooks, clientHue, initials } from "./hues";

describe("categoryLooks", () => {
  const known = ["Reiskosten", "Software & Abonnementen"];

  it("gives a category of the user a colour that is not in use yet", () => {
    const lookOf = categoryLooks([...known, "Beurs", "Cursus"]);
    const hues = [...known, "Beurs", "Cursus"].map((category) => lookOf(category).hue);
    expect(new Set(hues).size).toBe(4);
  });

  it("keeps the colours that are always there", () => {
    expect(categoryLooks(known)("Reiskosten").hue).toBe(categoryLooks([...known, "Beurs"])("Reiskosten").hue);
  });

  it("has one for every category, also with more of them than colours", () => {
    const many = Array.from({ length: 12 }, (_, index) => `Eigen ${index}`);
    expect(many.map(categoryLooks(many)).every((look) => look.hue)).toBe(true);
  });
});

describe("initials", () => {
  it("takes the first letters of the words that count", () => {
    expect(initials("Bakkerij De Korenbloem")).toBe("BK");
    expect(initials("Fietsen Jansen")).toBe("FJ");
    expect(initials("studio")).toBe("S");
    expect(initials("Stichting Kunst & Cultuur")).toBe("SC");
    expect(initials("De Boer")).toBe("B");
    expect(initials("  ")).toBe("?");
  });
});

it("a client keeps its colour", () => {
  expect(clientHue(7)).toBe(clientHue(7));
  expect(clientHue(7)).not.toBe(clientHue(8));
});
