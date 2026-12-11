import { describe, expect, it } from "bun:test";
import { detailChips, formatWatchDate, historyOrder, isLatinScript, languageName } from "./detail-format";

describe("detail-format", () => {
  it("names languages in Dutch", () => {
    expect(languageName("ja")).toBe("Japans");
    expect(languageName("en")).toBe("Engels");
    expect(languageName(null)).toBe("");
    expect(languageName("xx")).toBe("XX");
  });

  it("formats watch dates", () => {
    expect(formatWatchDate("2025-03-12")).toBe("12 mrt 2025");
    expect(formatWatchDate("2024-12-01")).toBe("1 dec 2024");
    expect(formatWatchDate("2025-05-03")).toBe("3 mei 2025");
    expect(formatWatchDate(null)).toBeNull();
    expect(formatWatchDate("onzin")).toBe("onzin");
  });

  it("builds the meta chips with every genre first", () => {
    expect(
      detailChips({
        genres: ["Comedy", "Music"],
        runtime: 124,
        directors: ["Wim Wenders"],
        language: "ja",
        imdbRating: 7.9,
      }),
    ).toEqual(["Komedie", "Muziek", "2u 4m", "Wim Wenders", "Japans", "IMDb 7,9"]);
    expect(detailChips({ genres: [], runtime: null, directors: [], language: null, imdbRating: null })).toEqual([]);
  });

  it("detects Latin-script titles", () => {
    expect(isLatinScript("Le Fabuleux Destin d'Amélie Poulain")).toBe(true);
    expect(isLatinScript("Smultronstället (1957)")).toBe(true);
    expect(isLatinScript("千と千尋の神隠し")).toBe(false);
    expect(isLatinScript("Москва слезам не верит")).toBe(false);
  });

  it("orders history newest first with undated watches last and marks the first watch", () => {
    const watch = (id: number, watchedOn: string | null, createdAt = id) => ({ id, watchedOn, note: null, createdAt });
    const ordered = historyOrder([watch(1, null), watch(2, "2020-01-01"), watch(3, "2024-05-05"), watch(4, "2022-02-02")]);
    expect(ordered.map((item) => item.id)).toEqual([3, 4, 2, 1]);
    expect(ordered.filter((item) => item.first).map((item) => item.id)).toEqual([2]);
    expect(historyOrder([watch(5, null)])[0].first).toBe(true);
    expect(historyOrder([])).toEqual([]);
  });
});
