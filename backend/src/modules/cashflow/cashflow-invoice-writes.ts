import { and, eq, isNull, ne, sql } from "drizzle-orm";
import db from "../../db/client";
import { cashflowClients, cashflowInvoiceLines, cashflowInvoices } from "../../db/schema";
import {
  computePaymentDueDate,
  DEFAULT_VAT_RATE,
  keepsPaymentDueDate,
  lineTotals,
  vatTotal,
} from "../../shared/cashflow";
import { ConflictError, ValidationError } from "../../utils/errors";
import type { CashflowClients } from "./cashflow-clients";
import { patch, patchText, trimOrNull } from "./cashflow-helpers";
import type { CashflowInvoices } from "./cashflow-invoices";
import type { CashflowProjects } from "./cashflow-projects";
import type { CashflowTradeNames } from "./cashflow-trade-names";
import type { InvoiceInput, InvoiceLineInput } from "./cashflow-types";

function assertRates(lines: InvoiceLineInput[] | undefined, isKor: boolean) {
  const lacksRate = lines?.some((line) => line.type !== "discount" && line.vatRate === undefined);
  if (!isKor && lacksRate) throw new ValidationError("cashflow.vatRateRequired");
}

function replaceLines(invoiceId: number, lines: InvoiceLineInput[]) {
  db.delete(cashflowInvoiceLines).where(eq(cashflowInvoiceLines.invoiceId, invoiceId)).run();
  const totals = lineTotals(lines);
  lines.forEach((line, i) => {
    const isDiscount = line.type === "discount";
    db.insert(cashflowInvoiceLines)
      .values({
        invoiceId,
        date: line.date ?? null,
        taskDescription: line.taskDescription,
        quantity: isDiscount ? 1 : line.quantity || 1,
        unitPrice: isDiscount ? 0 : (line.unitPrice ?? 0),
        totalCost: totals[i],
        type: line.type,
        discountType: isDiscount ? (line.discountType ?? null) : null,
        discountValue: isDiscount ? (line.discountValue ?? null) : null,
        vatRate: line.vatRate ?? null,
      })
      .run();
  });
}

function settleVat(invoiceId: number, isKor: boolean) {
  const ofInvoice = eq(cashflowInvoiceLines.invoiceId, invoiceId);
  if (isKor) db.update(cashflowInvoiceLines).set({ vatRate: null }).where(ofInvoice).run();
  const lines = db.select().from(cashflowInvoiceLines).where(ofInvoice).all();
  db.update(cashflowInvoices)
    .set({ vatTotal: vatTotal(lines) })
    .where(eq(cashflowInvoices.id, invoiceId))
    .run();
}

function printedContent(invoice: ReturnType<CashflowInvoices["getById"]>): string {
  const { invoiceNumber, dateCreated, dateService, paymentDueDate, isKor, clientId, tradeNameId, lines } = invoice;
  const printedLines = lines.map(({ id: _id, invoiceId: _invoiceId, ...line }) => line);
  return JSON.stringify([
    invoiceNumber,
    dateCreated,
    dateService,
    paymentDueDate,
    isKor,
    clientId,
    tradeNameId,
    printedLines,
  ]);
}

export class CashflowInvoiceWrites {
  constructor(
    private readonly invoices: CashflowInvoices,
    private readonly clients: CashflowClients,
    private readonly projects: CashflowProjects,
    private readonly tradeNames: CashflowTradeNames,
  ) {}

  private assertNumberFree(userId: number, invoiceNumber: string, excludeId?: number) {
    const conditions = [
      eq(cashflowClients.userId, userId),
      sql`LOWER(${cashflowInvoices.invoiceNumber}) = LOWER(${invoiceNumber})`,
    ];
    if (excludeId !== undefined) conditions.push(ne(cashflowInvoices.id, excludeId));
    const taken = db
      .select({ id: cashflowInvoices.id })
      .from(cashflowInvoices)
      .innerJoin(cashflowClients, eq(cashflowInvoices.clientId, cashflowClients.id))
      .where(and(...conditions))
      .get();
    if (taken) throw new ConflictError("cashflow.invoiceNumberInUse");
  }

  create(userId: number, data: InvoiceInput) {
    const invoiceNumber = data.invoiceNumber?.trim();
    if (!invoiceNumber) throw new ValidationError("cashflow.invoiceNumberRequired");
    this.assertNumberFree(userId, invoiceNumber);
    assertRates(data.lines, data.isKor ?? true);

    const project = data.projectId ? this.projects.getById(userId, data.projectId) : null;
    const clientId = data.clientId ?? project?.clientId;
    if (!clientId) throw new ValidationError("cashflow.clientRequired");
    const status = data.status ?? "draft";
    const client = this.clients.getById(userId, clientId);
    const dateCreated = data.dateCreated ?? null;

    const invoice = db
      .insert(cashflowInvoices)
      .values({
        clientId: client.id,
        projectId: project?.id ?? null,
        tradeNameId: this.tradeNames.ownedIdOrNull(userId, data.tradeNameId ?? project?.tradeNameId),
        invoiceNumber,
        name: trimOrNull(data.name),
        dateCreated,
        dateService: data.dateService ?? null,
        paymentDueDate: computePaymentDueDate(dateCreated, client.paymentTermDays),
        datePaid: data.datePaid !== undefined ? data.datePaid : status === "paid" ? Date.now() : null,
        status,
        isKor: data.isKor,
      })
      .returning()
      .get();

    replaceLines(invoice.id, data.lines ?? []);
    settleVat(invoice.id, invoice.isKor);
    return this.invoices.getById(userId, invoice.id);
  }

  update(userId: number, id: number, data: InvoiceInput) {
    const existing = this.invoices.requireOwned(userId, id);
    const before = printedContent(this.invoices.getById(userId, id));
    const invoiceNumber = data.invoiceNumber?.trim();
    if (data.invoiceNumber !== undefined) {
      if (!invoiceNumber) throw new ValidationError("cashflow.invoiceNumberRequired");
      this.assertNumberFree(userId, invoiceNumber, id);
    }

    const status = data.status ?? existing.status;
    const becamePaid = status === "paid" && existing.status !== "paid";
    const leftPaid = status !== "paid" && existing.status === "paid";
    const datePaid =
      data.datePaid !== undefined ? data.datePaid : becamePaid ? Date.now() : leftPaid ? null : existing.datePaid;
    const client = this.clients.getById(userId, data.clientId ?? existing.clientId);
    const dateCreated = patch(data.dateCreated, existing.dateCreated);
    const datesUntouched =
      existing.paymentDueDate !== null && data.clientId === undefined && data.dateCreated === undefined;
    const keepDueDate = datesUntouched || keepsPaymentDueDate(existing, { clientId: client.id, dateCreated });

    const isKor = patch(data.isKor, existing.isKor);
    assertRates(data.lines, isKor);
    db.update(cashflowInvoices)
      .set({
        clientId: client.id,
        projectId: patch(
          data.projectId === undefined ? undefined : data.projectId && this.projects.getById(userId, data.projectId).id,
          existing.projectId,
        ),
        tradeNameId: patch(
          data.tradeNameId === undefined ? undefined : this.tradeNames.ownedIdOrNull(userId, data.tradeNameId),
          existing.tradeNameId,
        ),
        invoiceNumber: invoiceNumber || existing.invoiceNumber,
        name: patchText(data.name, existing.name),
        dateCreated,
        dateService: patch(data.dateService, existing.dateService),
        paymentDueDate: keepDueDate
          ? existing.paymentDueDate
          : computePaymentDueDate(dateCreated, client.paymentTermDays),
        datePaid,
        status,
        isKor,
      })
      .where(eq(cashflowInvoices.id, id))
      .run();

    if (data.lines) replaceLines(id, data.lines);
    settleVat(id, isKor);
    const updated = this.invoices.getById(userId, id);
    if (printedContent(updated) === before) return updated;
    const changedAt = Date.now();
    db.update(cashflowInvoices).set({ changedAt }).where(eq(cashflowInvoices.id, id)).run();
    return { ...updated, changedAt };
  }

  setKorOfDrafts(userId: number, isKor: boolean) {
    const drafts = db
      .select({ id: cashflowInvoices.id })
      .from(cashflowInvoices)
      .innerJoin(cashflowClients, eq(cashflowInvoices.clientId, cashflowClients.id))
      .where(
        and(
          eq(cashflowClients.userId, userId),
          eq(cashflowInvoices.status, "draft"),
          ne(cashflowInvoices.isKor, isKor),
        ),
      )
      .all();
    for (const { id } of drafts) {
      if (!isKor) {
        const withoutRate = and(
          eq(cashflowInvoiceLines.invoiceId, id),
          ne(cashflowInvoiceLines.type, "discount"),
          isNull(cashflowInvoiceLines.vatRate),
        );
        db.update(cashflowInvoiceLines).set({ vatRate: DEFAULT_VAT_RATE }).where(withoutRate).run();
      }
      this.update(userId, id, { isKor });
    }
  }
}
