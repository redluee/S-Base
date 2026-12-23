import { LIST_PRICE_MAX_CENTS, type PriceRange } from "@backend/shared/lists";

const AMOUNT = String.raw`\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d+(?:[.,]\d{1,2})?`;

export function parseAmount(raw: string): number | null {
  const text = raw.trim();
  if (!new RegExp(`^(?:${AMOUNT})$`).test(text)) return null;
  const normalized = /^\d{1,3}(\.\d{3})+(,\d{1,2})?$/.test(text) ? text.replace(/\./g, "").replace(",", ".") : text.replace(",", ".");
  const cents = Math.round(Number.parseFloat(normalized) * 100);
  return Number.isFinite(cents) && cents >= 0 && cents <= LIST_PRICE_MAX_CENTS ? cents : null;
}

export function parsePriceInput(value: string): number | null {
  const cleaned = value
    .replace(/€|eur(o)?/gi, "")
    .replace(/,-|\.-/g, "")
    .replace(/-$/, "")
    .trim();
  return cleaned === "" ? null : parseAmount(cleaned);
}

const whole = new Intl.NumberFormat("nl-NL", { style: "currency", currency: "EUR", maximumFractionDigits: 0 });
const exact = new Intl.NumberFormat("nl-NL", { style: "currency", currency: "EUR", minimumFractionDigits: 2 });

export function formatPrice(cents: number): string {
  return (cents % 100 === 0 ? whole : exact).format(cents / 100);
}

export function formatRange(range: PriceRange): string {
  return range.min === range.max ? formatPrice(range.min) : `${formatPrice(range.min)} – ${formatPrice(range.max)}`;
}

export function priceLabel(cents: number | null, maxCents: number | null = null): string | null {
  if (cents === null) return null;
  return formatRange({ min: cents, max: Math.max(cents, maxCents ?? cents) });
}

export function priceInputValue(cents: number | null): string {
  if (cents === null) return "";
  return cents % 100 === 0 ? String(cents / 100) : (cents / 100).toFixed(2).replace(".", ",");
}
