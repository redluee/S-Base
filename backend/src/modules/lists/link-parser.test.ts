import { describe, expect, it } from "bun:test";
import { decodeEntities, parseLinkPreview, parsePriceCents, isUsablePreview } from "./link-parser";

describe("parsePriceCents", () => {
  it("parses European and English notations to cents", () => {
    expect(parsePriceCents("1.299,00")).toBe(129_900);
    expect(parsePriceCents("1299.00")).toBe(129_900);
    expect(parsePriceCents("€ 30")).toBe(3000);
    expect(parsePriceCents("€30,-")).toBe(3000);
    expect(parsePriceCents("1,299.50")).toBe(129_950);
    expect(parsePriceCents("1.299")).toBe(129_900);
    expect(parsePriceCents("49,95")).toBe(4995);
    expect(parsePriceCents("0.99")).toBe(99);
    expect(parsePriceCents("1 234,56 EUR")).toBe(123_456);
    expect(parsePriceCents(19.9)).toBe(1990);
    expect(parsePriceCents("29")).toBe(2900);
  });

  it("returns null for nothing usable", () => {
    expect(parsePriceCents(null)).toBeNull();
    expect(parsePriceCents(undefined)).toBeNull();
    expect(parsePriceCents("gratis")).toBeNull();
    expect(parsePriceCents("0")).toBeNull();
    expect(parsePriceCents("9999999999")).toBeNull();
  });
});

describe("decodeEntities", () => {
  it("decodes named and numeric entities and keeps unknown ones", () => {
    expect(decodeEntities("A &amp; B &#233; &#x20AC; &foo;")).toBe("A & B é € &foo;");
  });
});

describe("parseLinkPreview", () => {
  it("reads a JSON-LD Product with offers first", () => {
    const html = `<html><head><title>Fallback</title>
      <meta property="og:title" content="Meta title"><meta property="og:image" content="/meta.jpg">
      <script type="application/ld+json">{"@context":"https://schema.org","@type":"Product","name":"Toaster &amp; more",
      "image":["https://cdn.example.com/toaster.jpg"],"offers":{"@type":"Offer","priceCurrency":"EUR","price":"1299.00"}}</script>
      </head></html>`;
    expect(parseLinkPreview(html)).toEqual({
      title: "Toaster & more",
      imageUrl: "https://cdn.example.com/toaster.jpg",
      priceCents: 129_900,
      priceMaxCents: null,
    });
  });

  it("reads an AggregateOffer range inside a graph and skips non-EUR offers", () => {
    const html = `<script type="application/ld+json">{"@graph":[{"@type":"WebPage"},{"@type":["Product","Thing"],"name":"Kettle",
      "offers":[{"priceCurrency":"USD","price":"10"},{"@type":"AggregateOffer","priceCurrency":"EUR","lowPrice":"30","highPrice":"80"}]}]}</script>`;
    const preview = parseLinkPreview(html);
    expect(preview.title).toBe("Kettle");
    expect(preview.priceCents).toBe(3000);
    expect(preview.priceMaxCents).toBe(8000);
  });

  it("ignores prices in other currencies", () => {
    const html = `<script type="application/ld+json">{"@type":"Product","name":"Lamp","offers":{"priceCurrency":"USD","price":"10"}}</script>`;
    expect(parseLinkPreview(html).priceCents).toBeNull();
  });

  it("falls back to og and product meta tags", () => {
    const html = `<head><title>Page</title>
      <meta property="og:title" content="  Wall   clock ">
      <meta property="og:image" content="https://cdn.example.com/c.png">
      <meta property="product:price:amount" content="1.299,00"><meta property="product:price:currency" content="eur"></head>`;
    expect(parseLinkPreview(html)).toEqual({
      title: "Wall clock",
      imageUrl: "https://cdn.example.com/c.png",
      priceCents: 129_900,
      priceMaxCents: null,
    });
  });

  it("ignores meta prices without a euro currency", () => {
    const html = `<meta property="product:price:amount" content="10"><meta property="product:price:currency" content="USD">`;
    expect(parseLinkPreview(html).priceCents).toBeNull();
  });

  it("falls back to the title tag and survives broken JSON-LD", () => {
    const html = `<script type="application/ld+json">{ nope</script><title>
      Plain &amp; simple </title>`;
    expect(parseLinkPreview(html)).toEqual({
      title: "Plain & simple",
      imageUrl: null,
      priceCents: null,
      priceMaxCents: null,
    });
  });

  it("stays fast on a page built to slow the parser down", () => {
    const size = 1024 * 1024;
    const pages = ["<meta", "<script ", "<title", "<!--", "<meta content='"].map((part) =>
      part.repeat(size / part.length),
    );
    const started = performance.now();
    for (const page of [...pages, `<meta ${"a".repeat(size)}>`]) parseLinkPreview(page);
    expect(performance.now() - started).toBeLessThan(3000);
  });

  it("returns empty values for an empty page", () => {
    expect(parseLinkPreview("")).toEqual({ title: null, imageUrl: null, priceCents: null, priceMaxCents: null });
  });

  it("reads metadata inside noscript", () => {
    const page = `<head><noscript><meta property="og:title" content="Lamp"></noscript></head>`;
    expect(parseLinkPreview(page)).toMatchObject({ title: "Lamp" });
  });

  it("reads single-quoted and reversed meta attributes", () => {
    const html = `<meta content='Side table' property='og:title'>`;
    expect(parseLinkPreview(html).title).toBe("Side table");
  });
});

describe("isUsablePreview", () => {
  const page = (title: string, extra = "") => parseLinkPreview(`<title>${title}</title>${extra}`);

  it("rejects consent walls, bot checks and empty pages", () => {
    expect(isUsablePreview(page("Media Privacy Gate"))).toBe(false);
    expect(isUsablePreview(page("Just a moment..."))).toBe(false);
    expect(isUsablePreview(parseLinkPreview("<p>nothing</p>"))).toBe(false);
  });

  it("accepts normal pages and any page with a price", () => {
    expect(isUsablePreview(page("Sample kettle"))).toBe(true);
    const price =
      '<meta property="product:price:amount" content="10"><meta property="product:price:currency" content="EUR">';
    expect(isUsablePreview(page("Captcha the board game", price))).toBe(true);
  });
});
