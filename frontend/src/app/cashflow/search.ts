import { normalizeSearchString } from "@backend/shared/search";

/** Whether every word that was typed is somewhere in the texts of a record. Accents and capitals don't matter. */
export function matchesSearch(query: string, texts: (string | null | undefined)[]): boolean {
  const words = query.split(/\s+/).map(normalizeSearchString).filter(Boolean);
  if (words.length === 0) return true;
  const text = texts.map((part) => normalizeSearchString(part ?? "")).join(" ");
  return words.every((word) => text.includes(word));
}

/** An amount the ways it can be typed: "1210.50" and "1210,50". */
export function amountTexts(amount: number): string[] {
  const text = amount.toFixed(2);
  return [text, text.replace(".", ",")];
}
