import { and, desc, eq, gte, lt, lte, ne, or, sql } from "drizzle-orm";
import db from "../../db/client";
import { cashflowClients, cashflowInvoiceLines, cashflowInvoices } from "../../db/schema";
import { type InvoiceStatus, type KorLevel, korLevel, roundToCents, sumAmounts } from "../../shared/cashflow";
import { yearRange } from "./cashflow-helpers";

type ChargedInvoice = ReturnType<typeof chargedInvoices>[number];

export interface KorNotice {
  level: Exclude<KorLevel, "ok">;
  year: number;
  turnover: number;
  withoutVat: { id: number; invoiceNumber: string }[];
}

const chargedAt = sql<number>`COALESCE(${cashflowInvoices.dateCreated}, ${cashflowInvoices.dateService}, CAST(strftime('%s', ${cashflowInvoices.createdAt}) AS INTEGER) * 1000)`;
const net = sql<number>`COALESCE(SUM(${cashflowInvoiceLines.totalCost}), 0)`;

function charged(userId: number) {
  return and(eq(cashflowClients.userId, userId), ne(cashflowInvoices.status, "draft"));
}

function chargedInvoices(userId: number) {
  return db
    .select({
      id: cashflowInvoices.id,
      invoiceNumber: cashflowInvoices.invoiceNumber,
      isKor: cashflowInvoices.isKor,
      moment: chargedAt,
      net,
    })
    .from(cashflowInvoices)
    .innerJoin(cashflowClients, eq(cashflowInvoices.clientId, cashflowClients.id))
    .innerJoin(cashflowInvoiceLines, eq(cashflowInvoiceLines.invoiceId, cashflowInvoices.id))
    .where(charged(userId))
    .groupBy(cashflowInvoices.id)
    .orderBy(chargedAt, cashflowInvoices.id)
    .all()
    .map((invoice) => ({ ...invoice, year: new Date(invoice.moment).getFullYear() }));
}

const turnoverOf = (invoices: ChargedInvoice[]) => sumAmounts(invoices.map((invoice) => invoice.net));

function withoutVatOverLimit(invoices: ChargedInvoice[]) {
  if (korLevel(turnoverOf(invoices)) !== "over") return [];
  let turnover = 0;
  const crossing = invoices.findIndex((invoice) => {
    turnover = sumAmounts([turnover, invoice.net]);
    return korLevel(turnover) === "over";
  });
  return invoices
    .slice(crossing)
    .filter((invoice) => invoice.isKor && invoice.net > 0)
    .map(({ id, invoiceNumber }) => ({ id, invoiceNumber }));
}

function noticeOf(invoices: ChargedInvoice[], currentYear: number): KorNotice | null {
  const inYear = (year: number) => invoices.filter((invoice) => invoice.year === year);
  for (const year of [currentYear, currentYear - 1]) {
    const withoutVat = withoutVatOverLimit(inYear(year));
    if (withoutVat.length > 0) return { level: "over", year, turnover: turnoverOf(inYear(year)), withoutVat };
  }
  const turnover = turnoverOf(inYear(currentYear));
  const latest = invoices.reduce<ChargedInvoice | null>((last, one) => (last && last.id > one.id ? last : one), null);
  if (!latest?.isKor || korLevel(turnover) !== "near") return null;
  return { level: "near", year: currentYear, turnover, withoutVat: [] };
}

export function turnoverBefore(userId: number, invoice: { id: number; status: InvoiceStatus }) {
  const own = db.select({ moment: chargedAt }).from(cashflowInvoices).where(eq(cashflowInvoices.id, invoice.id)).get();
  const moment = own?.moment ?? Date.now();
  const { start, end } = yearRange(new Date(moment).getFullYear());
  const isEarlier =
    invoice.status === "draft"
      ? undefined
      : or(lt(chargedAt, moment), and(eq(chargedAt, moment), lt(cashflowInvoices.id, invoice.id)));
  const before = db
    .select({ net })
    .from(cashflowInvoices)
    .innerJoin(cashflowClients, eq(cashflowInvoices.clientId, cashflowClients.id))
    .innerJoin(cashflowInvoiceLines, eq(cashflowInvoiceLines.invoiceId, cashflowInvoices.id))
    .where(and(charged(userId), gte(chargedAt, start), lte(chargedAt, end), isEarlier))
    .get();
  return roundToCents(before?.net ?? 0);
}

export class CashflowKor {
  status(userId: number, now = new Date()) {
    const latest = db
      .select({ isKor: cashflowInvoices.isKor })
      .from(cashflowInvoices)
      .innerJoin(cashflowClients, eq(cashflowInvoices.clientId, cashflowClients.id))
      .where(eq(cashflowClients.userId, userId))
      .orderBy(desc(cashflowInvoices.id))
      .limit(1)
      .get();
    const invoices = chargedInvoices(userId);
    const notice = noticeOf(invoices, now.getFullYear());
    const years = [...Map.groupBy(invoices, (invoice) => invoice.year)];
    return {
      isActive: (latest?.isKor ?? true) && notice?.level !== "over",
      years: years.map(([year, inYear]) => ({ year, turnover: turnoverOf(inYear) })),
      notice,
    };
  }

  level(userId: number, now = new Date()): KorLevel {
    return this.status(userId, now).notice?.level ?? "ok";
  }
}
