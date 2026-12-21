import { describe, expect, test } from "bun:test";
import { shareToText } from "./share-params";

describe("shareToText", () => {
  test("returns empty text without params", () => {
    expect(shareToText({})).toBe("");
  });
  test("joins title, text and url on separate lines", () => {
    expect(shareToText({ title: "Titel", text: "Notitie", url: "https://example.com/a" })).toBe(
      "Titel\nNotitie\nhttps://example.com/a",
    );
  });
  test("does not repeat a url that is already in the text", () => {
    expect(shareToText({ text: "Kijk https://example.com/a", url: "https://example.com/a" })).toBe(
      "Kijk https://example.com/a",
    );
  });
  test("skips a title equal to the text and trims values", () => {
    expect(shareToText({ title: " Zelfde ", text: "Zelfde" })).toBe("Zelfde");
  });
  test("takes the first value of repeated params", () => {
    expect(shareToText({ url: ["https://example.com/x", "https://example.com/y"] })).toBe("https://example.com/x");
  });
});
