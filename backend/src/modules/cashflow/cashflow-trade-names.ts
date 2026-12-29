import { and, eq, getTableColumns, type SQL, sql } from "drizzle-orm";
import db from "../../db/client";
import { cashflowTradeNames } from "../../db/schema";
import { ConflictError, orNotFound, ValidationError } from "../../utils/errors";
import { patchText, trimOrNull } from "./cashflow-helpers";
import type { TradeNameInput } from "./cashflow-types";

function selectTradeNames(condition: SQL | undefined) {
  return db
    .select({
      ...getTableColumns(cashflowTradeNames),
      invoiceCount: sql<number>`(SELECT COUNT(*) FROM cashflow_invoices i LEFT JOIN cashflow_projects p ON i.project_id = p.id WHERE COALESCE(i.trade_name_id, p.trade_name_id) = cashflow_trade_names.id)`,
    })
    .from(cashflowTradeNames)
    .where(condition);
}

export class CashflowTradeNames {
  list(userId: number) {
    return selectTradeNames(eq(cashflowTradeNames.userId, userId)).all();
  }

  getById(userId: number, id: number) {
    return orNotFound(
      selectTradeNames(and(eq(cashflowTradeNames.id, id), eq(cashflowTradeNames.userId, userId))).get(),
      "cashflow.tradeNameNotFound",
    );
  }

  ownedIdOrNull(userId: number, id: number | null | undefined): number | null {
    return id ? this.getById(userId, id).id : null;
  }

  create(userId: number, data: TradeNameInput) {
    const displayName = data.displayName?.trim();
    if (!displayName) throw new ValidationError("cashflow.displayNameRequired");
    const { id } = db
      .insert(cashflowTradeNames)
      .values({
        userId,
        displayName,
        address: trimOrNull(data.address),
        iban: trimOrNull(data.iban),
        kvkNumber: trimOrNull(data.kvkNumber),
        vatNumber: trimOrNull(data.vatNumber),
      })
      .returning({ id: cashflowTradeNames.id })
      .get();
    return this.getById(userId, id);
  }

  update(userId: number, id: number, data: TradeNameInput) {
    const existing = this.getById(userId, id);
    db.update(cashflowTradeNames)
      .set({
        displayName: data.displayName?.trim() || existing.displayName,
        address: patchText(data.address, existing.address),
        iban: patchText(data.iban, existing.iban),
        kvkNumber: patchText(data.kvkNumber, existing.kvkNumber),
        vatNumber: patchText(data.vatNumber, existing.vatNumber),
      })
      .where(eq(cashflowTradeNames.id, id))
      .run();
    return this.getById(userId, id);
  }

  remove(userId: number, id: number) {
    const { invoiceCount } = this.getById(userId, id);
    if (invoiceCount) throw new ConflictError("cashflow.tradeNameHasInvoices", { count: invoiceCount });
    db.delete(cashflowTradeNames).where(eq(cashflowTradeNames.id, id)).run();
    return { deleted: true };
  }
}
