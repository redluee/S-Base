import { and, eq, sql } from "drizzle-orm";
import db from "../../db/client";
import { cashflowClients, cashflowInvoiceLines, cashflowInvoices } from "../../db/schema";
import { isOpenInvoice, sumAmounts } from "../../shared/cashflow";
import { daysBetween, today } from "../../shared/dates";
import { chargedAt, invoiceDate } from "./cashflow-dates";

export interface ClientYear {
  year: number;
  paid: number;
  open: number;
  planned: number;
}

type ClientInvoice = ReturnType<typeof invoicesOf>[number];

function invoicesOf(userId: number, clientId?: number) {
  return db
    .select({
      clientId: cashflowInvoices.clientId,
      status: cashflowInvoices.status,
      dateCreated: cashflowInvoices.dateCreated,
      datePaid: cashflowInvoices.datePaid,
      chargedAt,
      bookedAt: invoiceDate,
      net: sql<number>`COALESCE(SUM(${cashflowInvoiceLines.totalCost}), 0)`,
    })
    .from(cashflowInvoices)
    .innerJoin(cashflowClients, eq(cashflowInvoices.clientId, cashflowClients.id))
    .leftJoin(cashflowInvoiceLines, eq(cashflowInvoiceLines.invoiceId, cashflowInvoices.id))
    .where(
      and(
        eq(cashflowClients.userId, userId),
        clientId === undefined ? undefined : eq(cashflowInvoices.clientId, clientId),
      ),
    )
    .groupBy(cashflowInvoices.id)
    .all();
}

const netOf = (invoices: ClientInvoice[]) => sumAmounts(invoices.map((invoice) => invoice.net));
const paidOf = (invoices: ClientInvoice[]) => invoices.filter(({ status }) => status === "paid");
const dayOf = (moment: number) => today(new Date(moment));

function averageDaysToPay(invoices: ClientInvoice[]): number | null {
  const days = paidOf(invoices).flatMap(({ dateCreated, datePaid }) =>
    dateCreated === null || datePaid === null ? [] : [Math.max(daysBetween(dayOf(dateCreated), dayOf(datePaid)), 0)],
  );
  return days.length === 0 ? null : Math.round(days.reduce((sum, count) => sum + count, 0) / days.length);
}

function perYear(invoices: ClientInvoice[]): ClientYear[] {
  return [...Map.groupBy(invoices, ({ bookedAt }) => new Date(bookedAt).getFullYear())]
    .map(([year, inYear]) => ({
      year,
      paid: netOf(paidOf(inYear)),
      open: netOf(inYear.filter(({ status }) => isOpenInvoice(status))),
      planned: netOf(inYear.filter(({ status }) => status === "draft")),
    }))
    .sort((a, b) => a.year - b.year);
}

function statsOf(invoices: ClientInvoice[]) {
  const charged = invoices.filter(({ status }) => status !== "draft");
  return {
    income: netOf(paidOf(charged)),
    chargedCount: charged.length,
    paidCount: paidOf(charged).length,
    averageInvoice: charged.length === 0 ? null : sumAmounts([netOf(charged) / charged.length]),
    daysToPay: averageDaysToPay(charged),
    lastInvoiceAt: charged.length === 0 ? null : Math.max(...charged.map((invoice) => invoice.chargedAt)),
    years: perYear(invoices),
  };
}

export type ClientStats = ReturnType<typeof statsOf>;

export function clientStats(userId: number, clientId?: number): (clientId: number) => ClientStats {
  const perClient = Map.groupBy(invoicesOf(userId, clientId), (invoice) => invoice.clientId);
  return (id) => statsOf(perClient.get(id) ?? []);
}
