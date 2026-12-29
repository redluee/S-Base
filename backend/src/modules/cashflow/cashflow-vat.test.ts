import { beforeEach, describe, expect, it } from "bun:test";
import db from "../../db/client";
import { cashflowInvoices } from "../../db/schema";
import { setupTestDb } from "../../test-utils";
import type { InvoiceInput, InvoiceLineInput } from "./cashflow-types";
import { CashflowService } from "./index";

const DAY_IN_2026 = Date.UTC(2026, 2, 10);

describe("btw and the KOR", () => {
  let cashflow: CashflowService;
  let userId: number;
  let clientId: number;
  let count = 0;

  const service = (unitPrice: number, vatRate: InvoiceLineInput["vatRate"] = null): InvoiceLineInput => ({
    taskDescription: "Werk",
    type: "service",
    unitPrice,
    vatRate,
  });
  const create = (input: Partial<InvoiceInput>) => {
    count += 1;
    return cashflow.invoiceWrites.create(userId, {
      clientId,
      invoiceNumber: `T-${count}`,
      status: "sent",
      dateCreated: DAY_IN_2026,
      ...input,
    });
  };

  beforeEach(async () => {
    userId = (await setupTestDb()).adminId;
    cashflow = new CashflowService();
    db.delete(cashflowInvoices).run();
    clientId = cashflow.clients.create(userId, { name: "Bakkerij Voorbeeld" }).id;
  });

  it("adds the btw of every line to what has to be paid", () => {
    const invoice = create({ isKor: false, lines: [service(100, 21), service(100, 9), service(100, 0)] });
    expect(invoice.vatTotal).toBe(30);
    expect(invoice.total).toBe(330);
    expect(invoice.lines.map((line) => line.vatRate)).toEqual([21, 9, 0]);
    expect(cashflow.invoices.list(userId)[0]?.total).toBe(330);
  });

  it("charges none with the KOR, whatever the lines say", () => {
    const invoice = create({ isKor: true, lines: [service(100, 21)] });
    expect([invoice.vatTotal, invoice.total, invoice.lines[0]?.vatRate]).toEqual([0, 100, null]);
  });

  it("does not add btw to an invoice from before btw was calculated", () => {
    const old = create({ isKor: false, lines: [service(100), { ...service(21), taskDescription: "21% btw" }] });
    expect([old.vatTotal, old.total]).toEqual([0, 121]);
    expect(cashflow.invoiceWrites.update(userId, old.id, { name: "Anders" }).total).toBe(121);
  });

  it("follows a change of the KOR without new lines", () => {
    const invoice = create({ isKor: false, lines: [service(100, 21)] });
    expect(cashflow.invoiceWrites.update(userId, invoice.id, { isKor: true }).total).toBe(100);
  });

  it("refuses a line that does not say which btw it has, once the KOR does not apply", () => {
    const unknown = { taskDescription: "Werk", type: "service" as const, unitPrice: 100 };
    expect(() => create({ isKor: false, lines: [unknown] })).toThrow("cashflow.vatRateRequired");
    const invoice = create({ isKor: false, lines: [service(100, 21)] });
    expect(() => cashflow.invoiceWrites.update(userId, invoice.id, { lines: [unknown] })).toThrow(
      "cashflow.vatRateRequired",
    );
    expect(cashflow.invoices.getById(userId, invoice.id).total).toBe(121);
    expect(create({ isKor: true, lines: [unknown] }).total).toBe(100);
  });

  it("leaves nothing open after a credit invoice", () => {
    create({ isKor: false, lines: [service(112.5, 21)] });
    create({ isKor: false, lines: [service(-112.5, 21)] });
    expect(cashflow.clients.getById(userId, clientId).totalOpen).toBe(0);
  });

  it("counts a changed rate as a change of what was mailed", () => {
    const invoice = create({ isKor: false, lines: [service(100, 21)] });
    expect(cashflow.invoiceWrites.update(userId, invoice.id, { lines: [service(100, 21)] }).changedAt).toBeNull();
    expect(cashflow.invoiceWrites.update(userId, invoice.id, { lines: [service(100, 9)] }).changedAt).not.toBeNull();
  });

  it("shows what is open with btw and the turnover without", () => {
    const project = cashflow.projects.create(userId, { clientId, name: "Website" });
    create({ isKor: false, projectId: project.id, lines: [service(1000, 21), service(100, 9)] });
    create({ isKor: false, projectId: project.id, status: "paid", datePaid: DAY_IN_2026, lines: [service(200, 21)] });
    const stats = cashflow.dashboard.getStats(userId, 2026);
    expect(stats.open.total).toBe(1319);
    expect(stats.totalPaid12m).toBe(200);
    expect(stats.monthlyIncome[0]).toMatchObject({ paid: 200, open: 1100 });
    expect(stats.hasVat).toBe(true);
    expect(cashflow.clients.getById(userId, clientId).totalOpen).toBe(1319);
    const listed = cashflow.projects.list(userId).find(({ id }) => id === project.id);
    expect(listed).toMatchObject({ totalOpen: 1319, totalBilled: 242 });
  });

  it("knows no btw in a year with only the KOR", () => {
    create({ lines: [service(100)] });
    expect(cashflow.dashboard.getStats(userId, 2026).hasVat).toBe(false);
  });

  describe("the limit of the KOR", () => {
    it("adds up what was sent per year of the invoice, without btw and not by the day of the payment", () => {
      create({ lines: [service(9000)] });
      create({ lines: [service(1000)], status: "paid", datePaid: Date.UTC(2027, 0, 5) });
      create({ lines: [service(500)], dateCreated: Date.UTC(2025, 11, 30) });
      create({ lines: [service(700)], status: "draft" });
      create({ lines: [service(800, 21)], isKor: false });
      expect(cashflow.kor.status(userId).years).toEqual([
        { year: 2025, turnover: 500 },
        { year: 2026, turnover: 10_800 },
      ]);
    });

    const kor = (moment: number) => cashflow.kor.status(userId, new Date(moment));

    it("applies until an invoice is made without it", () => {
      expect(kor(DAY_IN_2026)).toMatchObject({ isActive: true, notice: null });
      create({ lines: [service(17_000)] });
      expect(kor(DAY_IN_2026)).toMatchObject({ isActive: true, notice: { level: "near" } });
      create({ isKor: false, lines: [service(1, 21)] });
      expect(kor(DAY_IN_2026)).toMatchObject({ isActive: false, notice: null });
    });

    it("warns from four fifths of the limit, also when a draft is made without the KOR", () => {
      create({ lines: [service(15_999)] });
      expect(kor(DAY_IN_2026).notice).toBeNull();
      create({ lines: [service(1)] });
      create({ status: "draft", isKor: false, lines: [service(1, 21)] });
      expect(kor(DAY_IN_2026).notice).toEqual({ level: "near", year: 2026, turnover: 16_000, withoutVat: [] });
      expect(cashflow.kor.level(userId, new Date(DAY_IN_2026))).toBe("near");
    });

    it("names the invoices without btw from the one that went over it, by date and not by when they were made", () => {
      const last = create({ lines: [service(3000)], dateCreated: Date.UTC(2026, 8, 1) });
      const crossing = create({ lines: [service(2000)], dateCreated: Date.UTC(2026, 7, 1) });
      create({ lines: [service(19_000)], dateCreated: Date.UTC(2026, 1, 1) });
      expect(kor(DAY_IN_2026)).toMatchObject({
        isActive: false,
        notice: {
          level: "over",
          turnover: 24_000,
          withoutVat: [crossing, last].map(({ id, invoiceNumber }) => ({ id, invoiceNumber })),
        },
      });
    });

    it("keeps saying so until those invoices have btw, also in the next year", () => {
      create({ lines: [service(19_000)] });
      const crossing = create({ lines: [service(2000)] });
      create({ status: "draft", isKor: false, lines: [service(1, 21)] });
      const nextYear = Date.UTC(2027, 0, 5);
      expect(kor(DAY_IN_2026).notice?.level).toBe("over");
      expect(kor(nextYear)).toMatchObject({ isActive: false, notice: { level: "over", year: 2026 } });
      expect(kor(Date.UTC(2028, 0, 5)).notice).toBeNull();
      cashflow.invoiceWrites.update(userId, crossing.id, { isKor: false, lines: [service(2000, 21)] });
      expect(kor(DAY_IN_2026).notice).toBeNull();
      expect(kor(nextYear).notice).toBeNull();
    });

    it("is not passed when an invoice was credited in the same year", () => {
      create({ lines: [service(19_000)] });
      create({ lines: [service(5000)] });
      create({ lines: [service(-5000)] });
      expect(kor(DAY_IN_2026).notice).toMatchObject({ level: "near", turnover: 19_000 });
    });

    it("gives with an invoice what was charged before it in that year", () => {
      const first = create({ lines: [service(12_000)] });
      const second = create({ lines: [service(9000)] });
      const third = create({ lines: [service(10)], dateCreated: Date.UTC(2026, 5, 1) });
      const draft = create({ lines: [service(5)], status: "draft", dateCreated: Date.UTC(2026, 0, 2) });
      const next = create({ lines: [service(5)], dateCreated: Date.UTC(2027, 0, 2) });
      const without = create({ lines: [service(5, 21)], isKor: false });
      const before = [first, second, third, draft, next, without].map(
        ({ id }) => cashflow.invoices.getById(userId, id).turnoverBefore,
      );
      expect(before).toEqual([0, 12_000, 21_005, 21_015, 0, 21_000]);
    });
  });
});
