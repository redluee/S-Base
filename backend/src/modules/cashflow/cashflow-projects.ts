import { and, desc, eq, inArray, sql, type SQL } from "drizzle-orm";
import db from "../../db/client";
import { cashflowClients, cashflowInvoices, cashflowProjects, cashflowTradeNames } from "../../db/schema";
import { OPEN_INVOICE_STATUSES } from "../../shared/cashflow";
import { ConflictError, orNotFound, ValidationError } from "../../utils/errors";
import type { CashflowClients } from "./cashflow-clients";
import { patch, patchText, trimOrNull } from "./cashflow-helpers";
import type { CashflowTradeNames } from "./cashflow-trade-names";
import type { ProjectInput } from "./cashflow-types";

const invoiceTotal = (condition: SQL) =>
  sql<number>`(SELECT COALESCE(SUM(il.total_cost), 0) FROM cashflow_invoice_lines il INNER JOIN cashflow_invoices i ON il.invoice_id = i.id WHERE i.project_id = ${cashflowProjects.id} AND ${condition})`;

export class CashflowProjects {
  constructor(
    private readonly clients: CashflowClients,
    private readonly tradeNames: CashflowTradeNames,
  ) {}

  private select(userId: number, condition?: SQL) {
    return db
      .select({
        id: cashflowProjects.id,
        name: cashflowProjects.name,
        description: cashflowProjects.description,
        location: cashflowProjects.location,
        createdAt: cashflowProjects.createdAt,
        clientId: cashflowClients.id,
        clientName: cashflowClients.name,
        clientEmail: cashflowClients.email,
        tradeNameId: cashflowTradeNames.id,
        tradeNameDisplay: cashflowTradeNames.displayName,
        invoiceCount: sql<number>`(SELECT COUNT(*) FROM cashflow_invoices WHERE project_id = ${cashflowProjects.id})`,
        totalBilled: invoiceTotal(sql`i.status = 'paid'`),
        totalOpen: invoiceTotal(inArray(sql`i.status`, [...OPEN_INVOICE_STATUSES])),
      })
      .from(cashflowProjects)
      .innerJoin(cashflowClients, eq(cashflowProjects.clientId, cashflowClients.id))
      .leftJoin(cashflowTradeNames, eq(cashflowProjects.tradeNameId, cashflowTradeNames.id))
      .where(and(eq(cashflowClients.userId, userId), condition));
  }

  list(userId: number, clientId?: number) {
    return this.select(userId, clientId ? eq(cashflowProjects.clientId, clientId) : undefined)
      .orderBy(desc(cashflowProjects.createdAt))
      .all();
  }

  private summary(userId: number, id: number) {
    return orNotFound(this.select(userId, eq(cashflowProjects.id, id)).get(), "cashflow.projectNotFound");
  }

  getById(userId: number, id: number) {
    const row = db
      .select({
        id: cashflowProjects.id,
        name: cashflowProjects.name,
        description: cashflowProjects.description,
        location: cashflowProjects.location,
        createdAt: cashflowProjects.createdAt,
        clientId: cashflowClients.id,
        clientName: cashflowClients.name,
        clientAddress: cashflowClients.address,
        clientEmail: cashflowClients.email,
        clientKvk: cashflowClients.kvkNumber,
        standardRate: cashflowClients.standardRate,
        tradeNameId: cashflowTradeNames.id,
        tradeNameDisplay: cashflowTradeNames.displayName,
        tradeNameAddress: cashflowTradeNames.address,
        tradeNameIban: cashflowTradeNames.iban,
        tradeNameKvk: cashflowTradeNames.kvkNumber,
      })
      .from(cashflowProjects)
      .innerJoin(cashflowClients, eq(cashflowProjects.clientId, cashflowClients.id))
      .leftJoin(cashflowTradeNames, eq(cashflowProjects.tradeNameId, cashflowTradeNames.id))
      .where(and(eq(cashflowProjects.id, id), eq(cashflowClients.userId, userId)))
      .get();
    return orNotFound(row, "cashflow.projectNotFound");
  }

  private findRow(userId: number, id: number) {
    const row = db
      .select({ project: cashflowProjects })
      .from(cashflowProjects)
      .innerJoin(cashflowClients, eq(cashflowProjects.clientId, cashflowClients.id))
      .where(and(eq(cashflowProjects.id, id), eq(cashflowClients.userId, userId)))
      .get();
    return orNotFound(row, "cashflow.projectNotFound").project;
  }

  create(userId: number, data: ProjectInput) {
    const name = data.name?.trim();
    if (!name) throw new ValidationError("cashflow.projectNameRequired");
    if (data.clientId === undefined) throw new ValidationError("cashflow.clientRequired");
    const { id } = db
      .insert(cashflowProjects)
      .values({
        clientId: this.clients.getById(userId, data.clientId).id,
        tradeNameId: this.tradeNames.ownedIdOrNull(userId, data.tradeNameId),
        name,
        description: trimOrNull(data.description),
        location: trimOrNull(data.location),
      })
      .returning({ id: cashflowProjects.id })
      .get();
    return this.summary(userId, id);
  }

  update(userId: number, id: number, data: ProjectInput) {
    const existing = this.findRow(userId, id);
    const changesClient = data.clientId !== undefined && data.clientId !== existing.clientId;
    if (changesClient && this.summary(userId, id).invoiceCount > 0) {
      throw new ConflictError("cashflow.projectClientFixed");
    }
    db.update(cashflowProjects)
      .set({
        clientId: data.clientId === undefined ? existing.clientId : this.clients.getById(userId, data.clientId).id,
        tradeNameId: patch(
          data.tradeNameId === undefined ? undefined : this.tradeNames.ownedIdOrNull(userId, data.tradeNameId),
          existing.tradeNameId,
        ),
        name: data.name?.trim() || existing.name,
        description: patchText(data.description, existing.description),
        location: patchText(data.location, existing.location),
      })
      .where(eq(cashflowProjects.id, id))
      .run();
    return this.summary(userId, id);
  }

  remove(userId: number, id: number, deleteInvoices: boolean) {
    const { tradeNameId } = this.findRow(userId, id);
    if (deleteInvoices) {
      db.delete(cashflowInvoices).where(eq(cashflowInvoices.projectId, id)).run();
    } else {
      db.update(cashflowInvoices)
        .set({ projectId: null, tradeNameId: sql`COALESCE(${cashflowInvoices.tradeNameId}, ${tradeNameId})` })
        .where(eq(cashflowInvoices.projectId, id))
        .run();
    }
    db.delete(cashflowProjects).where(eq(cashflowProjects.id, id)).run();
    return { deleted: true };
  }
}
