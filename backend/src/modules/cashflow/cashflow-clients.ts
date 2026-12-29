import { and, count, eq } from "drizzle-orm";
import db from "../../db/client";
import { cashflowClients, cashflowInvoices } from "../../db/schema";
import { DEFAULT_PAYMENT_TERM_DAYS, isValidPaymentTerm } from "../../shared/cashflow";
import { ConflictError, orNotFound, ValidationError } from "../../utils/errors";
import { patch, patchText, trimOrNull } from "./cashflow-helpers";
import type { ClientInput } from "./cashflow-types";

function validPaymentTerm(days: number | undefined) {
  if (days !== undefined && !isValidPaymentTerm(days)) throw new ValidationError("cashflow.paymentTermInvalid");
  return days;
}

export class CashflowClients {
  list(userId: number) {
    return db.select().from(cashflowClients).where(eq(cashflowClients.userId, userId)).all();
  }

  getById(userId: number, id: number) {
    return orNotFound(
      db
        .select()
        .from(cashflowClients)
        .where(and(eq(cashflowClients.id, id), eq(cashflowClients.userId, userId)))
        .get(),
      "cashflow.clientNotFound",
    );
  }

  create(userId: number, data: ClientInput) {
    const name = data.name?.trim();
    if (!name) throw new ValidationError("cashflow.clientNameRequired");
    const paymentTermDays = validPaymentTerm(data.paymentTermDays) ?? DEFAULT_PAYMENT_TERM_DAYS;
    return db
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
      .returning()
      .get();
  }

  update(userId: number, id: number, data: ClientInput) {
    const existing = this.getById(userId, id);
    const paymentTermDays = validPaymentTerm(data.paymentTermDays) ?? existing.paymentTermDays;
    return db
      .update(cashflowClients)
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
      .returning()
      .get();
  }

  remove(userId: number, id: number) {
    this.getById(userId, id);
    const invoices = db
      .select({ count: count() })
      .from(cashflowInvoices)
      .where(eq(cashflowInvoices.clientId, id))
      .get();
    if (invoices?.count) throw new ConflictError("cashflow.clientHasInvoices", invoices);
    db.delete(cashflowClients).where(eq(cashflowClients.id, id)).run();
    return { deleted: true };
  }
}
