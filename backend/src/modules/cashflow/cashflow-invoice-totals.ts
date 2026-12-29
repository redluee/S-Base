import { and, inArray, type SQL, sql } from "drizzle-orm";
import { OPEN_INVOICE_STATUSES } from "../../shared/cashflow";
import { startOfToday } from "../../shared/dates";

export function invoiceTotals(belongsTo: SQL) {
  const total = (condition: SQL | undefined) =>
    sql<number>`(SELECT COALESCE(SUM(i.vat_total + (SELECT COALESCE(SUM(il.total_cost), 0) FROM cashflow_invoice_lines il WHERE il.invoice_id = i.id)), 0) FROM cashflow_invoices i WHERE ${belongsTo} AND ${condition})`;
  const isOpen = inArray(sql`i.status`, [...OPEN_INVOICE_STATUSES]);
  return {
    totalBilled: total(sql`i.status = 'paid'`),
    totalOpen: total(isOpen),
    totalOverdue: total(and(isOpen, sql`i.payment_due_date < ${startOfToday()}`)),
  };
}
