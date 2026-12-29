import { LIST_PRICE_MAX_CENTS, normalizeLine } from "../../shared/lists";

export interface LinkPreview {
  title: string | null;
  imageUrl: string | null;
  priceCents: number | null;
  priceMaxCents: number | null;
}

const NAMED_ENTITIES: Record<string, string> = {
  amp: "&",
  lt: "<",
  gt: ">",
  quot: '"',
  apos: "'",
  nbsp: " ",
  euro: "€",
};

export function decodeEntities(value: string): string {
  return value.replace(/&(#x[0-9a-f]+|#\d+|[a-z]+);/gi, (match, body: string) => {
    if (body[0] === "#") {
      const code =
        body[1].toLowerCase() === "x" ? Number.parseInt(body.slice(2), 16) : Number.parseInt(body.slice(1), 10);
      return Number.isInteger(code) && code > 0 && code <= 0x10ffff ? String.fromCodePoint(code) : match;
    }
    return NAMED_ENTITIES[body.toLowerCase()] ?? match;
  });
}

export function parsePriceCents(value: string | number | null | undefined): number | null {
  if (value === null || value === undefined) return null;
  const text = String(value)
    .replace(/[^\d.,]/g, "")
    .replace(/^[.,]+|[.,]+$/g, "");
  if (!/\d/.test(text)) return null;
  const lastComma = text.lastIndexOf(",");
  const lastDot = text.lastIndexOf(".");
  let integer: string;
  let fraction = "";
  const split = (at: number) => {
    integer = text.slice(0, at).replace(/[.,]/g, "");
    fraction = text.slice(at + 1);
  };
  integer = text.replace(/[.,]/g, "");
  if (lastComma >= 0 && lastDot >= 0) {
    split(Math.max(lastComma, lastDot));
  } else if (lastComma >= 0 || lastDot >= 0) {
    const at = Math.max(lastComma, lastDot);
    const separator = text[at];
    const occurrences = text.split(separator).length - 1;
    const after = text.length - at - 1;
    const thousands = occurrences > 1 || (after === 3 && text.slice(0, at) !== "0" && at <= 3);
    if (!thousands) split(at);
  }
  const cents = Math.round(Number(`${integer || "0"}.${fraction.slice(0, 6) || "0"}`) * 100);
  return Number.isFinite(cents) && cents > 0 && cents <= LIST_PRICE_MAX_CENTS ? cents : null;
}

interface PageFacts {
  meta: Map<string, string>;
  jsonLd: string[];
  title: string;
}

function textCollector() {
  const texts: string[] = [];
  return {
    texts,
    element: () => void texts.push(""),
    text: (part: { text: string }) => void texts.push(`${texts.pop() ?? ""}${part.text}`),
  };
}

const NOSCRIPT_TAG = /<\/?noscript\b[^<>]*>/gi;

function readPage(html: string): PageFacts {
  const meta = new Map<string, string>();
  const jsonLd = textCollector();
  const titles = textCollector();
  new HTMLRewriter()
    .on("meta", {
      element(tag) {
        const key = (tag.getAttribute("property") ?? tag.getAttribute("name") ?? "").toLowerCase();
        const content = tag.getAttribute("content");
        if (key && content !== null && !meta.has(key)) meta.set(key, decodeEntities(content));
      },
    })
    .on('script[type*="application/ld+json" i]', jsonLd)
    .on("title", titles)
    .transform(html.replace(NOSCRIPT_TAG, ""));
  return { meta, jsonLd: jsonLd.texts, title: titles.texts[0] ?? "" };
}

function jsonLdNodes(scripts: string[]): Record<string, unknown>[] {
  const nodes: Record<string, unknown>[] = [];
  const visit = (value: unknown, depth: number) => {
    if (depth > 6 || typeof value !== "object" || value === null) return;
    if (Array.isArray(value)) {
      for (const entry of value) visit(entry, depth + 1);
      return;
    }
    const node = value as Record<string, unknown>;
    nodes.push(node);
    visit(node["@graph"], depth + 1);
  };
  for (const script of scripts) {
    try {
      visit(JSON.parse(script.trim()), 0);
    } catch {}
  }
  return nodes;
}

function hasType(node: Record<string, unknown>, type: string): boolean {
  const value = node["@type"];
  return Array.isArray(value) ? value.includes(type) : value === type;
}

function asText(value: unknown): string | null {
  if (typeof value === "string") return value;
  if (typeof value === "number") return String(value);
  return null;
}

function imageOf(value: unknown): string | null {
  if (typeof value === "string") return value;
  if (Array.isArray(value)) return imageOf(value[0]);
  if (typeof value === "object" && value !== null) return asText((value as Record<string, unknown>).url);
  return null;
}

function offersOf(value: unknown): Record<string, unknown>[] {
  if (Array.isArray(value)) return value.flatMap(offersOf);
  if (typeof value !== "object" || value === null) return [];
  const offer = value as Record<string, unknown>;
  return [offer, ...offersOf(offer.offers)];
}

function offerPrices(product: Record<string, unknown>): { low: number; high: number } | null {
  for (const offer of offersOf(product.offers)) {
    const spec =
      typeof offer.priceSpecification === "object" && offer.priceSpecification !== null
        ? (offer.priceSpecification as Record<string, unknown>)
        : {};
    const currency = asText(offer.priceCurrency) ?? asText(spec.priceCurrency);
    if (currency?.toUpperCase() !== "EUR") continue;
    const low = parsePriceCents(asText(offer.lowPrice) ?? asText(offer.price) ?? asText(spec.price));
    if (low === null) continue;
    const high = parsePriceCents(asText(offer.highPrice));
    return { low, high: high !== null && high >= low ? high : low };
  }
  return null;
}

function cleanTitle(value: string | null | undefined): string | null {
  const title = value ? normalizeLine(decodeEntities(value)) : "";
  return title.length > 0 ? title : null;
}

export function parseLinkPreview(html: string): LinkPreview {
  const { meta, jsonLd, title } = readPage(html);
  const product = jsonLdNodes(jsonLd).find((node) => hasType(node, "Product"));
  const prices = product ? offerPrices(product) : null;
  const metaCurrency = (meta.get("product:price:currency") ?? meta.get("og:price:currency") ?? "").toUpperCase();
  const metaPrice =
    metaCurrency === "EUR" ? parsePriceCents(meta.get("product:price:amount") ?? meta.get("og:price:amount")) : null;
  const priceCents = prices?.low ?? metaPrice;
  const priceMaxCents = prices && prices.high > prices.low ? prices.high : null;
  const image = (product ? imageOf(product.image) : null) ?? meta.get("og:image:secure_url") ?? meta.get("og:image");
  return {
    title:
      cleanTitle(product ? asText(product.name) : null) ??
      cleanTitle(meta.get("og:title")) ??
      cleanTitle(meta.get("twitter:title")) ??
      cleanTitle(title),
    imageUrl: image?.trim() || null,
    priceCents,
    priceMaxCents,
  };
}

const WALL_TITLE =
  /privacy ?gate|just a moment|attention required|access denied|are you a robot|robot check|captcha|verify you are human|toegang geweigerd/i;

export function isUsablePreview(preview: LinkPreview): boolean {
  if (preview.priceCents !== null) return true;
  if (preview.title && WALL_TITLE.test(preview.title)) return false;
  return preview.title !== null || preview.imageUrl !== null;
}
