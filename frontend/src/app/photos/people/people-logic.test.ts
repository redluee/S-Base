import { describe, expect, it } from "bun:test";
import { groupPeople, matchPeople, reviewKey, sameName } from "./people-logic";

const person = (id: string, name: string | null, count = 1) => ({ id, name, count, faceId: null, hidden: false });
const people = [person("1", "Joanne", 2), person("2", "Anna", 5), person("3", null, 9)];

describe("people", () => {
  it("compares names without case", () => {
    expect(sameName("Zoë", " zoë ")).toBe(true);
    expect(sameName(null, "")).toBe(false);
  });

  it("suggests named people, those starting with the input first", () => {
    expect(matchPeople(people, "an").map((match) => match.name)).toEqual(["Anna", "Joanne"]);
  });

  it("keeps unnamed people apart and sorts by photos", () => {
    const { named, unnamed } = groupPeople(people);
    expect(named.map((entry) => entry.id)).toEqual(["2", "1"]);
    expect(unnamed.map((entry) => entry.id)).toEqual(["3"]);
  });
});

describe("reviewKey", () => {
  it("maps J, N and S", () => {
    expect(["J", "n", "s", "x"].map((key) => reviewKey({ key }))).toEqual(["yes", "no", "skip", null]);
  });

  it("stays quiet while typing, repeating or with a modifier", () => {
    expect(reviewKey({ key: "j", repeat: true })).toBeNull();
    expect(reviewKey({ key: "n", metaKey: true })).toBeNull();
    expect(reviewKey({ key: "s", target: { tagName: "INPUT" } as unknown as EventTarget })).toBeNull();
  });
});
