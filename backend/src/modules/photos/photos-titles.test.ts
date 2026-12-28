import { describe, expect, it } from "bun:test";
import type { Cluster } from "./photos-cluster";
import { suggestTitle, type TitlePlace } from "./photos-titles";

const title = (kind: Cluster["kind"], places: TitlePlace[]) =>
  suggestTitle(
    { kind, ids: places.map((_, index) => String(index)), startAt: "", endAt: "" },
    (id) => places[Number(id)],
  );
const place = (name: string, country: string | null = "Italië") => ({ name, country });

describe("suggested titles", () => {
  it("names one or two places", () => {
    expect(title("trip", [place("Rome"), place("Rome"), place("Venetië")])).toBe("Rome, Venetië");
  });

  it("uses the countries for a trip along more places", () => {
    expect(title("trip", [place("Rome"), place("Venetië"), place("Vernazza")])).toBe("Italië");
    expect(title("trip", [place("Rome"), place("Venetië"), place("Bled", "Slovenië")])).toBe("Italië, Slovenië");
  });

  it("falls back to the most photographed places", () => {
    const places = [place("A"), place("B", null), place("B", null), place("C"), place("C"), place("C")];
    expect(title("trip", places)).toBe("C, B");
  });

  it("names an occasion after its main place", () => {
    expect(title("occasion", [place("Utrecht"), place("Utrecht"), place("Zeist")])).toBe("Utrecht");
    expect(title("occasion", [])).toBe("");
  });
});
