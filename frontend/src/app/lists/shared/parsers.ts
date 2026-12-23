import { LIST_ITEM_TITLE_MAX, normalizeLine, normalizeUrl } from "@backend/shared/lists";
import { parseAmount } from "./price";

export interface WishInput {
  title: string;
  url: string | null;
  priceCents: number | null;
  priceMaxCents: number | null;
}

export interface QuoteInput {
  title: string;
  author: string | null;
}

export function domainOf(url: string | null | undefined): string | null {
  if (!url) return null;
  try {
    return new URL(url).hostname.replace(/^www\./, "") || null;
  } catch {
    return null;
  }
}

export function titleFromUrl(url: string): string {
  const domain = domainOf(url);
  if (!domain) return url;
  let segments: string[] = [];
  try {
    segments = new URL(url).pathname.split("/").filter(Boolean);
  } catch {}
  const readable = [...segments].reverse().map((segment) => {
    let text = segment;
    try {
      text = decodeURIComponent(segment);
    } catch {}
    return text.replace(/\.[a-z0-9]{2,5}$/i, "").replace(/[-_+]+/g, " ").trim();
  });
  const pick = readable.find((text) => /[a-z]{3,}/i.test(text) && text.length <= 90 && !/^[0-9a-f]{12,}$/i.test(text));
  return pick ? pick.charAt(0).toUpperCase() + pick.slice(1) : domain;
}

export function displayTitle(item: { title: string; url: string | null }): string {
  return item.url && item.title === item.url ? titleFromUrl(item.url) : item.title;
}

function looksLikeUrl(token: string, explicitOnly: boolean): string | null {
  if (explicitOnly && !/^(https?:\/\/|www\.)/i.test(token)) return null;
  const url = normalizeUrl(token);
  const host = domainOf(url);
  return url && host && /\.[a-z]{2,}$/i.test(host) ? url : null;
}

const NUM = String.raw`(\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d+(?:[.,]\d{1,2})?)`;
const SUFFIX = String.raw`(?:,-|\.-|-)?`;
const RANGE = new RegExp(String.raw`(?:€\s*)?${NUM}\s*${SUFFIX}\s*[-–—]\s*(?:€\s*)?${NUM}\s*${SUFFIX}\s*(?:euro|eur)?\s*$`, "i");
const EURO = new RegExp(String.raw`(?:€\s*${NUM}|${NUM}\s*€|${NUM}\s*(?:euro|eur))\s*${SUFFIX}\s*$`, "i");
const DASHED = new RegExp(String.raw`\s${NUM}\s*[,.]-$`);
const BARE = new RegExp(String.raw`\s${NUM.replace("\\d+(?:[.,]\\d{1,2})?", "\\d+[.,]\\d{2}")}$`);

interface Priced {
  rest: string;
  min: number;
  max: number | null;
}

function trailingPrice(text: string): Priced | null {
  const range = RANGE.exec(text);
  if (range && (/€/.test(range[0]) || /euro|eur/i.test(range[0]))) {
    const a = parseAmount(range[1]);
    const b = parseAmount(range[2]);
    if (a !== null && b !== null) return { rest: text.slice(0, range.index), min: Math.min(a, b), max: Math.max(a, b) };
  }
  const euro = EURO.exec(text);
  if (euro) {
    const cents = parseAmount(euro[1] ?? euro[2] ?? euro[3]);
    if (cents !== null) return { rest: text.slice(0, euro.index), min: cents, max: null };
  }
  const bare = DASHED.exec(text) ?? BARE.exec(text);
  const cents = bare ? parseAmount(bare[1]) : null;
  return bare && cents !== null ? { rest: text.slice(0, bare.index), min: cents, max: null } : null;
}

const tidy = (value: string) => normalizeLine(value).replace(/[\s,:;–—-]+$/, "").trim();

export function parseWishInput(input: string): WishInput {
  const line = normalizeLine(input).slice(0, LIST_ITEM_TITLE_MAX);
  const whole = looksLikeUrl(line, false);
  if (whole) return { title: whole, url: whole, priceCents: null, priceMaxCents: null };
  const words = line.split(" ");
  const at = words.findIndex((word) => looksLikeUrl(word, true) !== null);
  const url = at === -1 ? null : looksLikeUrl(words[at], true);
  const text = at === -1 ? line : words.filter((_, i) => i !== at).join(" ");
  const priced = trailingPrice(text);
  const title = priced ? tidy(priced.rest) : tidy(text);
  if (!title) {
    if (url) return { title: url, url, priceCents: priced?.min ?? null, priceMaxCents: priced?.max ?? null };
    return { title: line, url: null, priceCents: null, priceMaxCents: null };
  }
  return { title, url, priceCents: priced?.min ?? null, priceMaxCents: priced?.max ?? null };
}

const QUOTE_OPEN = "\"“„«‘'‚»";
const QUOTE_CLOSE = "\"”“»‘'’«";
const SEPARATOR = /\s[-–—]\s(?!.*\s[-–—]\s)/;

function stripQuotes(value: string): string {
  let text = value.trim();
  if (text.length > 1 && QUOTE_OPEN.includes(text[0]) && QUOTE_CLOSE.includes(text[text.length - 1])) {
    text = text.slice(1, -1);
  } else if (text.length > 0 && QUOTE_OPEN.includes(text[0]) && !QUOTE_CLOSE.includes(text[text.length - 1])) {
    text = text.slice(1);
  }
  return text.trim();
}

export function parseQuoteInput(input: string): QuoteInput {
  const line = normalizeLine(input).slice(0, LIST_ITEM_TITLE_MAX);
  const match = SEPARATOR.exec(line);
  if (match) {
    const quote = line.slice(0, match.index).trim();
    const author = line.slice(match.index + match[0].length).trim();
    const split = !(QUOTE_OPEN.includes(quote[0] ?? "") && !QUOTE_CLOSE.includes(quote[quote.length - 1] ?? ""));
    if (split && stripQuotes(quote) && author) return { title: stripQuotes(quote), author };
  }
  return { title: stripQuotes(line) || line, author: null };
}

export function splitLines(input: string): string[] {
  return input
    .split(/\r?\n/)
    .map((line) => normalizeLine(line))
    .filter(Boolean);
}
