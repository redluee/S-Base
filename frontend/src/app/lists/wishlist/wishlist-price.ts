import { parsePriceInput } from "../shared/price";

export type PriceResult =
  | { ok: true; priceCents: number | null; priceMaxCents: number | null }
  | { ok: false; field: "min" | "max" };

export function resolvePrice(minText: string, maxText: string): PriceResult {
  const min = parsePriceInput(minText);
  if (minText.trim() && min === null) return { ok: false, field: "min" };
  const max = parsePriceInput(maxText);
  if (maxText.trim() && max === null) return { ok: false, field: "max" };
  if (min === null) return { ok: true, priceCents: null, priceMaxCents: null };
  if (max === null || max === min) return { ok: true, priceCents: min, priceMaxCents: null };
  return { ok: true, priceCents: Math.min(min, max), priceMaxCents: Math.max(min, max) };
}
