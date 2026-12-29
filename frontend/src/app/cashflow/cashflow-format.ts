import { APP_TIME_ZONE } from "@backend/shared/dates";
import { t } from "@/lib/lang";

const euro = new Intl.NumberFormat("nl-NL", { style: "currency", currency: "EUR" });
const wholeNumber = new Intl.NumberFormat("nl-NL", { maximumFractionDigits: 0 });

export function formatEuro(amount: number): string {
  return euro.format(amount);
}

/** For the scale of a chart, where cents are noise: "2.000". */
export function formatWhole(amount: number): string {
  return wholeNumber.format(amount);
}

/** "1 factuur" or "2 facturen": a text key, with its singular under the same key ending in "One". */
export function formatCount(key: string, count: number): string {
  return t(count === 1 ? `${key}One` : key, { count: String(count) });
}

const DATE_STYLES = {
  long: { day: "numeric", month: "long", year: "numeric" },
  short: { day: "numeric", month: "short", year: "numeric" },
} satisfies Record<string, Intl.DateTimeFormatOptions>;

export function formatDate(
  timestamp: number | null | undefined,
  style: keyof typeof DATE_STYLES = "short",
  empty = "—",
): string {
  if (!timestamp) return empty;
  return new Date(timestamp).toLocaleDateString("nl-NL", { ...DATE_STYLES[style], timeZone: APP_TIME_ZONE });
}

/** "december 2026" for the key "2026-12". */
export function formatMonth(month: string): string {
  return new Date(`${month}-01T12:00:00Z`).toLocaleDateString("nl-NL", {
    month: "long",
    year: "numeric",
    timeZone: "UTC",
  });
}

/**
 * Reads a typed amount the Dutch way: "1.234,56", "24,20" and "24.20" all work. Null when it is not a number.
 * A single dot followed by three digits groups thousands ("1.250"), unless the number starts with a zero.
 */
export function parseAmount(text: string): number | null {
  const typed = text.replace(/[\s€]/g, "");
  if (!/^\d*(?:[.,]\d+)*[.,]?$/.test(typed) || !/\d/.test(typed)) return null;
  const decimalAt = Math.max(typed.lastIndexOf(","), typed.lastIndexOf("."));
  if (decimalAt === -1) return Number(typed);
  const groupsThousands = typed[decimalAt] === "." && /^[1-9]\d{0,2}(?:\.\d{3})+$/.test(typed);
  if (groupsThousands) return Number(typed.replaceAll(".", ""));
  const whole = typed.slice(0, decimalAt);
  if (/[.,]/.test(whole) && !/^\d{1,3}(?:[.,]\d{3})+$/.test(whole)) return null;
  return Number(`${whole.replace(/[.,]/g, "") || "0"}.${typed.slice(decimalAt + 1) || "0"}`);
}

/** The text of an amount in a field: "82,50", "75" or, for a quantity, "7,5". */
export function amountText(value: number | "" | null | undefined, kind: "money" | "quantity" = "money"): string {
  if (value === "" || value === null || value === undefined) return "";
  return (kind === "money" && !Number.isInteger(value) ? value.toFixed(2) : String(value)).replace(".", ",");
}
