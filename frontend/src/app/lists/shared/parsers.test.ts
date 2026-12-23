import { describe, expect, it } from "bun:test";
import { displayTitle, domainOf, parseQuoteInput, parseWishInput, splitLines, titleFromUrl } from "./parsers";
import { formatPrice, formatRange, parseAmount, parsePriceInput, priceInputValue, priceLabel } from "./price";

describe("parseWishInput", () => {
  it("reads a trailing 150,- without a euro sign", () => {
    expect(parseWishInput("Tent 150,-")).toMatchObject({ title: "Tent", priceCents: 15000 });
    expect(parseWishInput("Fiets 28")).toMatchObject({ title: "Fiets 28", priceCents: null });
  });

  it("turns a bare URL into a link whose title is the URL itself", () => {
    expect(parseWishInput("https://www.winkel.nl/p/gouden-broodrooster")).toEqual({
      title: "https://www.winkel.nl/p/gouden-broodrooster",
      url: "https://www.winkel.nl/p/gouden-broodrooster",
      priceCents: null,
      priceMaxCents: null,
    });
    expect(parseWishInput("winkel.nl/x").url).toBe("https://winkel.nl/x");
  });

  it("splits title, link and trailing price", () => {
    expect(parseWishInput("Broodrooster https://winkel.nl/x €45")).toEqual({
      title: "Broodrooster",
      url: "https://winkel.nl/x",
      priceCents: 4500,
      priceMaxCents: null,
    });
  });

  it("reads euro formats", () => {
    expect(parseWishInput("Lamp €10")).toMatchObject({ title: "Lamp", priceCents: 1000 });
    expect(parseWishInput("Lamp € 10,-")).toMatchObject({ title: "Lamp", priceCents: 1000 });
    expect(parseWishInput("Lamp 12,50")).toMatchObject({ title: "Lamp", priceCents: 1250 });
    expect(parseWishInput("Lamp 12.50 euro")).toMatchObject({ title: "Lamp", priceCents: 1250 });
    expect(parseWishInput("Bank €1.299,00")).toMatchObject({ title: "Bank", priceCents: 129900 });
  });

  it("reads ranges and orders them", () => {
    expect(parseWishInput("Fiets €30 - €80")).toMatchObject({ title: "Fiets", priceCents: 3000, priceMaxCents: 8000 });
    expect(parseWishInput("Fiets €80-30")).toMatchObject({ priceCents: 3000, priceMaxCents: 8000 });
  });

  it("leaves plain numbers in the title", () => {
    expect(parseWishInput("iPad 11")).toMatchObject({ title: "iPad 11", priceCents: null });
    expect(parseWishInput("Boek 10-20")).toMatchObject({ title: "Boek 10-20", priceCents: null });
    expect(parseWishInput("v2.0 gids")).toMatchObject({ url: null });
  });

  it("keeps the text when only a price is typed", () => {
    expect(parseWishInput("12,50")).toEqual({ title: "12,50", url: null, priceCents: null, priceMaxCents: null });
  });
});

describe("parseQuoteInput", () => {
  it("strips quotes and splits the author on the last separator", () => {
    expect(parseQuoteInput("“Wees jezelf” - Iemand")).toEqual({ title: "Wees jezelf", author: "Iemand" });
    expect(parseQuoteInput('"Een - twee" — Naam Achternaam')).toEqual({ title: "Een - twee", author: "Naam Achternaam" });
    expect(parseQuoteInput("Doe maar gewoon – Anoniem")).toEqual({ title: "Doe maar gewoon", author: "Anoniem" });
  });

  it("does not split inside quotation marks or on hyphenated words", () => {
    expect(parseQuoteInput('"Een - twee"')).toEqual({ title: "Een - twee", author: null });
    expect(parseQuoteInput("Zelf-vertrouwen helpt")).toEqual({ title: "Zelf-vertrouwen helpt", author: null });
  });

  it("keeps the whole line when a side is empty", () => {
    expect(parseQuoteInput("Tekst - ")).toEqual({ title: "Tekst -", author: null });
  });
});

describe("url helpers", () => {
  it("finds the domain", () => {
    expect(domainOf("https://www.winkel.nl/a")).toBe("winkel.nl");
    expect(domainOf(null)).toBeNull();
    expect(domainOf("nonsense")).toBeNull();
  });

  it("makes a readable title", () => {
    expect(titleFromUrl("https://www.winkel.nl/producten/gouden-broodrooster-2000.html?x=1")).toBe("Gouden broodrooster 2000");
    expect(titleFromUrl("https://winkel.nl/")).toBe("winkel.nl");
    expect(titleFromUrl("https://winkel.nl/p/123456")).toBe("winkel.nl");
  });

  it("shows the readable title only while the title still equals the url", () => {
    const url = "https://winkel.nl/p/lamp-groot";
    expect(displayTitle({ title: url, url })).toBe("Lamp groot");
    expect(displayTitle({ title: "Lamp", url })).toBe("Lamp");
  });

  it("splits pasted lines", () => {
    expect(splitLines("a\n\n  b  \r\nc")).toEqual(["a", "b", "c"]);
  });
});

describe("price", () => {
  it("parses amounts", () => {
    expect(parseAmount("12,50")).toBe(1250);
    expect(parseAmount("1.299")).toBe(129900);
    expect(parseAmount("abc")).toBeNull();
    expect(parsePriceInput("€ 10,-")).toBe(1000);
    expect(parsePriceInput("")).toBeNull();
  });

  it("formats in nl-NL", () => {
    expect(formatPrice(4500).replace(/\s/g, " ")).toBe("€ 45");
    expect(formatPrice(1250).replace(/\s/g, " ")).toBe("€ 12,50");
    expect(formatRange({ min: 3000, max: 8000 }).replace(/\s/g, " ")).toBe("€ 30 – € 80");
    expect(priceLabel(null)).toBeNull();
    expect(priceLabel(3000, 8000)?.replace(/\s/g, " ")).toBe("€ 30 – € 80");
    expect(priceInputValue(1250)).toBe("12,50");
    expect(priceInputValue(1000)).toBe("10");
  });
});
