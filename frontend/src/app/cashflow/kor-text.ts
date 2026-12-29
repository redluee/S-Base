import { KOR_LIMIT, korLevel, sumAmounts } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import type { CashflowInvoiceFull, CashflowKorStatus } from "@/lib/api";
import { t } from "@/lib/lang";
import { formatEuro } from "./cashflow-format";

type KorInvoice = Pick<CashflowInvoiceFull, "isKor" | "turnoverBefore" | "total" | "vatTotal" | "dateCreated">;

const netOf = ({ total, vatTotal }: KorInvoice) => sumAmounts([total, -vatTotal]);
const turnoverWith = (invoice: KorInvoice) => sumAmounts([invoice.turnoverBefore, netOf(invoice)]);

/** The KOR stops at the invoice that goes over the limit, so that one and the ones after it need btw. */
export const exceedsKor = (invoice: KorInvoice) => invoice.isKor && netOf(invoice) > 0 && korLevel(turnoverWith(invoice)) === "over";

/** How far the limit still is with this invoice, or how far over it. */
export function korHint(invoice: KorInvoice): string {
  const left = sumAmounts([KOR_LIMIT, -turnoverWith(invoice)]);
  const year = today(new Date(invoice.dateCreated ?? Date.now())).slice(0, 4);
  return t(left < 0 ? "cashflow.kor.hintOver" : "cashflow.kor.hintLeft", { amount: formatEuro(Math.abs(left)), limit: formatEuro(KOR_LIMIT), year });
}

export interface KorNotice {
  level: "near" | "over";
  year: number;
  turnover: number;
  /** What is left until the limit, or how far over it. */
  distance: number;
  crossedBy: CashflowKorStatus["years"][number]["crossedBy"];
}

/** What there is to say about the KOR this year; nothing while the limit is far away or the KOR does not apply. */
export function korNotice({ isActive, years }: CashflowKorStatus, now = new Date()): KorNotice | null {
  const year = Number(today(now).slice(0, 4));
  const { turnover = 0, crossedBy = null } = years.find((entry) => entry.year === year) ?? {};
  const level = korLevel(turnover);
  if (!isActive || level === "ok") return null;
  return { level, year, turnover, distance: Math.abs(sumAmounts([KOR_LIMIT, -turnover])), crossedBy };
}
