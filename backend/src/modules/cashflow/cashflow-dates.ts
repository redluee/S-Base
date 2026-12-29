import { sql } from "drizzle-orm";
import { cashflowInvoices } from "../../db/schema";

export const chargedAt = sql<number>`COALESCE(${cashflowInvoices.dateCreated}, ${cashflowInvoices.dateService}, CAST(strftime('%s', ${cashflowInvoices.createdAt}) AS INTEGER) * 1000)`;
export const invoiceDate = sql<number>`COALESCE(${cashflowInvoices.datePaid}, ${chargedAt})`;
