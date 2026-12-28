import { describe, expect, it } from "bun:test";
import { parseQuery, type SearchVocabulary } from "./photos-query";

const vocabulary: SearchVocabulary = {
  people: [{ id: "p1", label: "Zoë Jansen", names: ["Zoë Jansen", "Zoë"] }],
  places: [
    { id: "pl1", label: "Venetië", names: ["Venetië"] },
    { id: "pl2", label: "Den Haag", names: ["Den Haag"] },
  ],
  events: [{ id: "e1", label: "Venetië", names: ["Venetië"] }],
};

const parse = (query: string) => parseQuery(query, vocabulary, 2026);

describe("search query", () => {
  it("reads colours, people, places and dates in Dutch and English", () => {
    const result = parse("Rode auto van zoe in Venetie zomer 2023");
    expect(result).toMatchObject({
      colors: ["rood"],
      personIds: ["p1"],
      placeIds: ["pl1"],
      eventIds: ["e1"],
      date: { years: [2023], ranges: [["06-01", "08-31"]] },
      rest: ["auto"],
    });
    expect(result.chips.map((chip) => chip.kind)).toEqual(["color", "person", "place", "date", "date", "content"]);
    expect(parse("blue car").colors).toEqual(["blauw"]);
  });

  it("matches names of several words and possessives", () => {
    expect(parse("den haag")).toMatchObject({ placeIds: ["pl2"], rest: [] });
    expect(parse("Zoë's fiets")).toMatchObject({ rest: ["Zoës", "fiets"] });
    expect(parse("Zoë Jansen").personIds).toEqual(["p1"]);
  });

  it("understands periods, last year and kinds", () => {
    expect(parse("video kerst vorig jaar")).toMatchObject({
      kind: "video",
      date: { years: [2025], ranges: [["12-24", "12-26"]] },
      rest: [],
    });
    expect(parse("oud en nieuw").date.ranges).toEqual([
      ["12-31", "12-31"],
      ["01-01", "01-01"],
    ]);
    expect(parse("favoriete foto's maart")).toMatchObject({ date: { ranges: [["03-01", "03-31"]] } });
    expect(parse("favorieten")).toMatchObject({ favorite: true, rest: [] });
  });

  it("ignores stop words and keeps the remainder", () => {
    expect(parse("de hond op het strand")).toMatchObject({ rest: ["hond", "strand"], colors: [] });
    expect(parse("constructor")).toMatchObject({ kind: null, rest: ["constructor"] });
  });
});
