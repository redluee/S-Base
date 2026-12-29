import { and, desc, eq, gte, lt, lte, ne, or, sql } from "drizzle-orm";
import db from "../../db/client";
import { cashflowClients, cashflowInvoiceLines, cashflowInvoices } from "../../db/schema";
import { type InvoiceStatus, type KorLevel, korLevel, roundToCents, sumAmounts } from "../../shared/cashflow";
import { yearRange } from "./cashflow-helpers";

export interface KorYear {
  year: number;
  turnover: number;
  crossedBy: { id: number; invoiceNumber: string } | null;
}

const chargedAt = sql<number>`COALESCE(${cashflowInvoices.dateCreated}, ${cashflowInvoices.dateService}, CAST(strftime('%s', ${cashflowInvoices.createdAt}) AS INTEGER) * 1000)`;
const net = sql<number>`COALESCE(SUM(${cashflowInvoiceLines.totalCost}), 0)`;

function charged(userId: number) {
  return and(eq(cashflowClients.userId, userId), ne(cashflowInvoices.status, "draft"));
}

function turnoverPerYear(userId: number): KorYear[] {
  const invoices = db
    .select({ id: cashflowInvoices.id, invoiceNumber: cashflowInvoices.invoiceNumber, moment: chargedAt, net })
    .from(cashflowInvoices)
    .innerJoin(cashflowClients, eq(cashflowInvoices.clientId, cashflowClients.id))
    .innerJoin(cashflowInvoiceLines, eq(cashflowInvoiceLines.invoiceId, cashflowInvoices.id))
    .where(charged(userId))
    .groupBy(cashflowInvoices.id)
    .orderBy(chargedAt, cashflowInvoices.id)
    .all();
  const years = new Map<number, KorYear>();
  for (const { id, invoiceNumber, moment, net } of invoices) {
    const year = new Date(moment).getFullYear();
    const known = years.get(year) ?? { year, turnover: 0, crossedBy: null };
    const turnover = sumAmounts([known.turnover, net]);
    const crosses = !known.crossedBy && korLevel(turnover) === "over";
    years.set(year, { year, turnover, crossedBy: crosses ? { id, invoiceNumber } : known.crossedBy });
  }
  return [...years.values()];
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
  status(userId: number) {
    const latest = db
      .select({ isKor: cashflowInvoices.isKor })
      .from(cashflowInvoices)
      .innerJoin(cashflowClients, eq(cashflowInvoices.clientId, cashflowClients.id))
      .where(eq(cashflowClients.userId, userId))
      .orderBy(desc(cashflowInvoices.id))
      .limit(1)
      .get();
    return { isActive: latest?.isKor ?? true, years: turnoverPerYear(userId) };
  }

  level(userId: number, now = new Date()): KorLevel {
    const { isActive, years } = this.status(userId);
    if (!isActive) return "ok";
    return korLevel(years.find(({ year }) => year === now.getFullYear())?.turnover ?? 0);
  }
}
