import { describe, expect, test } from "bun:test";
import { makeItem, makeList, makeOption } from "../engine/test-data";
import { chosenOption, optionLook, orderOptions } from "./wishlist-options";

const item = makeItem(makeList().id);
const a = makeOption(item.id, { title: "A", position: 1 });
const b = makeOption(item.id, { title: "B", position: 2, verdict: "rejected" });
const c = makeOption(item.id, { title: "C", position: 3, verdict: "chosen" });
const d = makeOption(item.id, { title: "D", position: 4 });

describe("orderOptions", () => {
  test("chosen first, rejected last, otherwise stable", () => {
    expect(orderOptions([a, b, c, d]).map((o) => o.title)).toEqual(["C", "A", "D", "B"]);
  });
});

describe("optionLook", () => {
  test("dims open options only while one is chosen", () => {
    expect(optionLook(a, [a, c])).toBe("dimmed");
    expect(optionLook(c, [a, c])).toBe("chosen");
    expect(optionLook(b, [a, b, c])).toBe("rejected");
    expect(optionLook(a, [a, d])).toBe("plain");
  });
  test("finds the chosen option", () => {
    expect(chosenOption([a, c])?.title).toBe("C");
    expect(chosenOption([a, d])).toBeUndefined();
  });
});
