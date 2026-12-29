import { and, eq, getTableColumns, inArray, type SQL, sql } from "drizzle-orm";
import db from "../../db/client";
import { cashflowClients } from "../../db/schema";
import { DEFAULT_PAYMENT_TERM_DAYS, isValidPaymentTerm, OPEN_INVOICE_STATUSES } from "../../shared/cashflow";
import { ConflictError, orNotFound, ValidationError } from "../../utils/errors";
import { patch, patchText, trimOrNull } from "./cashflow-helpers";
import type { ClientInput } from "./cashflow-types";

function validPaymentTerm(days: number | undefined) {
  if (days !== undefined && !isValidPaymentTerm(days)) throw new ValidationError("cashflow.paymentTermInvalid");
  return days;
}

const isOpen = inArray(sql`i.status`, [...OPEN_INVOICE_STATUSES]);
const invoiceTotal = (condition: SQL | undefined) =>
  sql<number>`(SELECT COALESCE(SUM(il.total_cost), 0) FROM cashflow_invoice_lines il INNER JOIN cashflow_invoices i ON il.invoice_id = i.id WHERE i.client_id = cashflow_clients.id AND ${condition})`;

function selectClients(condition: SQL | undefined) {
  const startOfToday = new Date().setHours(0, 0, 0, 0);
  return db
    .select({
      ...getTableColumns(cashflowClients),
      invoiceCount: sql<number>`(SELECT COUNT(*) FROM cashflow_invoices WHERE client_id = cashflow_clients.id)`,
      projectCount: sql<number>`(SELECT COUNT(*) FROM cashflow_projects WHERE client_id = cashflow_clients.id)`,
      totalOpen: invoiceTotal(isOpen),
      totalOverdue: invoiceTotal(and(isOpen, sql`i.payment_due_date < ${startOfToday}`)),
      lastTradeNameId: sql<
        number | null
      >`(SELECT COALESCE(i.trade_name_id, p.trade_name_id) AS sender FROM cashflow_invoices i LEFT JOIN cashflow_projects p ON i.project_id = p.id WHERE i.client_id = cashflow_clients.id AND sender IS NOT NULL ORDER BY i.id DESC LIMIT 1)`,
    })
    .from(cashflowClients)
    .where(condition);
}

export class CashflowClients {
  list(userId: number) {
    return selectClients(eq(cashflowClients.userId, userId))
      .all()
      .sort((a, b) => a.name.localeCompare(b.name, "nl"));
  }

  getById(userId: number, id: number) {
    return orNotFound(
      selectClients(and(eq(cashflowClients.id, id), eq(cashflowClients.userId, userId))).get(),
      "cashflow.clientNotFound",
    );
  }

  create(userId: number, data: ClientInput) {
    const name = data.name?.trim();
    if (!name) throw new ValidationError("cashflow.clientNameRequired");
    const paymentTermDays = validPaymentTerm(data.paymentTermDays) ?? DEFAULT_PAYMENT_TERM_DAYS;
    const { id } = db
      .insert(cashflowClients)
      .values({
        userId,
        name,
        address: trimOrNull(data.address),
        email: trimOrNull(data.email),
        kvkNumber: trimOrNull(data.kvkNumber),
        standardRate: data.standardRate ?? null,
        paymentTermDays,
        contractPdfPath: trimOrNull(data.contractPdfPath),
        contractPdfName: trimOrNull(data.contractPdfName),
      })
      .returning({ id: cashflowClients.id })
      .get();
    return this.getById(userId, id);
  }

  update(userId: number, id: number, data: ClientInput) {
    const existing = this.getById(userId, id);
    const paymentTermDays = validPaymentTerm(data.paymentTermDays) ?? existing.paymentTermDays;
    db.update(cashflowClients)
      .set({
        name: data.name?.trim() || existing.name,
        address: patchText(data.address, existing.address),
        email: patchText(data.email, existing.email),
        kvkNumber: patchText(data.kvkNumber, existing.kvkNumber),
        standardRate: patch(data.standardRate, existing.standardRate),
        paymentTermDays,
        contractPdfPath: patchText(data.contractPdfPath, existing.contractPdfPath),
        contractPdfName: patchText(data.contractPdfName, existing.contractPdfName),
      })
      .where(eq(cashflowClients.id, id))
      .run();
    return this.getById(userId, id);
  }

  remove(userId: number, id: number) {
    const { invoiceCount } = this.getById(userId, id);
    if (invoiceCount) throw new ConflictError("cashflow.clientHasInvoices", { count: invoiceCount });
    db.delete(cashflowClients).where(eq(cashflowClients.id, id)).run();
    return { deleted: true };
  }
}
