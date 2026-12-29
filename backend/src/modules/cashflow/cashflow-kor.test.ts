import { beforeEach, describe, expect, it } from "bun:test";
import db from "../../db/client";
import { cashflowInvoices } from "../../db/schema";
import { setupTestDb } from "../../test-utils";
import type { InvoiceInput, InvoiceLineInput } from "./cashflow-types";
import { CashflowService } from "./index";

describe("the KOR of a business", () => {
  let cashflow: CashflowService;
  let userId: number;
  let otherId: number;
  let clientId: number;
  let count = 0;

  const line = (unitPrice: number, part: Partial<InvoiceLineInput> = {}): InvoiceLineInput => ({
    taskDescription: "Werk",
    type: "service",
    unitPrice,
    vatRate: null,
    ...part,
  });
  const create = (input: Partial<InvoiceInput>) => {
    count += 1;
    return cashflow.invoiceWrites.create(userId, { clientId, invoiceNumber: `K-${count}`, ...input });
  };
  const status = () => cashflow.kor.status(userId);

  beforeEach(async () => {
    const ids = await setupTestDb();
    userId = ids.adminId;
    otherId = ids.testerId;
    cashflow = new CashflowService();
    db.delete(cashflowInvoices).run();
    clientId = cashflow.clients.create(userId, { name: "Bakkerij Voorbeeld" }).id;
  });

  it("follows the last invoice until it is chosen, and the choice after that", () => {
    expect(status()).toMatchObject({ usesKor: true, isChosen: false, isActive: true });
    create({ isKor: false, lines: [line(100, { vatRate: 21 })] });
    expect(status()).toMatchObject({ usesKor: false, isChosen: false, isActive: false });
    expect(cashflow.kor.choose(userId, true)).toMatchObject({ usesKor: true, isChosen: true, isActive: true });
    create({ isKor: false, lines: [line(100, { vatRate: 21 })] });
    expect(status().usesKor).toBe(true);
    expect(cashflow.kor.choose(userId, false).usesKor).toBe(false);
  });

  it("is of one user", () => {
    cashflow.kor.choose(userId, false);
    expect(cashflow.kor.status(otherId)).toMatchObject({ usesKor: true, isChosen: false });
  });

  it("does not apply to new invoices once the limit was passed, though it was chosen", () => {
    cashflow.kor.choose(userId, true);
    create({ status: "sent", dateCreated: Date.now(), isKor: true, lines: [line(21_000)] });
    expect(status()).toMatchObject({ usesKor: true, isActive: false, notice: { level: "over" } });
  });

  it("stays off for the rest of the year after the invoices over the limit got their btw", () => {
    cashflow.kor.choose(userId, true);
    const thisYear = new Date().getFullYear();
    create({ status: "sent", dateCreated: Date.now(), isKor: false, lines: [line(21_000, { vatRate: 21 })] });
    expect(status()).toMatchObject({ usesKor: true, isActive: false, notice: null });
    expect(cashflow.kor.status(userId, new Date(thisYear + 1, 5, 1)).isActive).toBe(true);
  });

  it("does not warn for the limit of who chose not to use it", () => {
    create({ status: "sent", dateCreated: Date.now(), isKor: true, lines: [line(17_000)] });
    expect(status().notice?.level).toBe("near");
    expect(cashflow.kor.choose(userId, false).notice).toBeNull();
  });

  it("gives the drafts that differ the choice when asked, and leaves what was sent alone", () => {
    const draft = create({ isKor: true, lines: [line(100), line(0, { type: "discount", discountValue: 10 })] });
    const sent = create({ status: "sent", isKor: true, lines: [line(100)] });
    expect(cashflow.kor.choose(userId, false).differentDrafts).toBe(1);
    expect(cashflow.invoices.getById(userId, draft.id).total).toBe(90);

    expect(cashflow.kor.applyToDrafts(userId).differentDrafts).toBe(0);
    const changed = cashflow.invoices.getById(userId, draft.id);
    expect([changed.isKor, changed.total, changed.lines.map(({ vatRate }) => vatRate)]).toEqual([
      false,
      108.9,
      [21, null],
    ]);
    expect(cashflow.invoices.getById(userId, sent.id)).toMatchObject({ isKor: true, total: 100 });

    cashflow.kor.choose(userId, true);
    cashflow.kor.applyToDrafts(userId);
    expect(cashflow.invoices.getById(userId, draft.id)).toMatchObject({ isKor: true, total: 90 });
  });
});
