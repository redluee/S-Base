import { describe, expect, it } from "bun:test";
import type { CashflowInvoiceFull } from "@/lib/api";
import { aboutInvoice, isDueDateInView, lineText, periodText, statusLine } from "./invoice-view";

const now = new Date("2026-12-29T09:00:00Z");
const day = (month: number, date: number, year = 2026) => Date.UTC(year, month - 1, date);

const line: CashflowInvoiceFull["lines"][number] = {
  id: 1,
  invoiceId: 1,
  date: day(12, 18),
  taskDescription: "Ontwerp",
  quantity: 4,
  unitPrice: 75,
  totalCost: 300,
  type: "hours",
  discountType: null,
  discountValue: null,
  vatRate: null,
};

describe("statusLine", () => {
  it("says when an open invoice has to be paid and how long that still is", () => {
    const open = (paymentDueDate: number | null) => statusLine({ status: "sent", paymentDueDate, datePaid: null }, now);
    expect(open(day(1, 3, 2027))).toBe("Uiterlijk 3 januari 2027 · nog 5 dagen");
    expect(open(day(12, 29))).toBe("Uiterlijk 29 december 2026 · vandaag betalen");
    expect(open(null)).toBe("Openstaand");
  });

  it("says how late an invoice is", () => {
    expect(statusLine({ status: "overdue", paymentDueDate: day(12, 28), datePaid: null }, now)).toBe(
      "Uiterlijk 28 december 2026 · 1 dag te laat",
    );
  });

  it("says when an invoice was paid, and only that a draft is a draft", () => {
    expect(statusLine({ status: "paid", paymentDueDate: day(12, 28), datePaid: day(12, 20) }, now)).toBe("Betaald op 20 december 2026");
    expect(statusLine({ status: "paid", paymentDueDate: day(12, 28), datePaid: null }, now)).toBe("Betaald");
    expect(statusLine({ status: "draft", paymentDueDate: day(12, 28), datePaid: null }, now)).toBe("Concept");
  });
});

describe("isDueDateInView", () => {
  it("leaves the due date to the details when the status line is about something else", () => {
    expect(isDueDateInView({ status: "sent", paymentDueDate: day(12, 28) })).toBe(true);
    expect(isDueDateInView({ status: "overdue", paymentDueDate: day(12, 28) })).toBe(true);
    for (const status of ["paid", "draft"] as const) expect(isDueDateInView({ status, paymentDueDate: day(12, 28) })).toBe(false);
  });
});

describe("aboutInvoice", () => {
  it("names the project, or the subject of an invoice without one", () => {
    expect(aboutInvoice({ clientName: "Voorbeeld BV", projectName: "Nieuwe website", name: "Fase 2" })).toBe("Voorbeeld BV · Nieuwe website");
    expect(aboutInvoice({ clientName: "Voorbeeld BV", projectName: null, name: "Fase 2" })).toBe("Voorbeeld BV · Fase 2");
    expect(aboutInvoice({ clientName: "Voorbeeld BV", projectName: null, name: null })).toBe("Voorbeeld BV");
  });
});

describe("lineText", () => {
  const texts = (over: Partial<typeof line>, dateCreated: number | null = day(12, 20), vatTotal = 0) => {
    const { title, meta, isMissing } = lineText({ ...line, ...over }, { dateCreated, vatTotal });
    return [title, meta.replaceAll("\u00a0", " "), isMissing];
  };

  it("says what, how much and when, with the year only when it is another one", () => {
    expect(texts({})).toEqual(["Ontwerp", "4 uur × € 75,00 · 18 dec", false]);
    expect(texts({}, day(1, 2, 2027))).toEqual(["Ontwerp", "4 uur × € 75,00 · 18 dec 2026", false]);
    expect(texts({}, null)).toEqual(["Ontwerp", "4 uur × € 75,00 · 18 dec 2026", false]);
    expect(texts({ date: null })).toEqual(["Ontwerp", "4 uur × € 75,00", false]);
  });

  it("names the btw of a line only when it is not the usual one", () => {
    expect(texts({ vatRate: 21 }, null, 63)[1]).toBe("4 uur × € 75,00 · 18 dec 2026");
    expect(texts({ vatRate: 9 }, null, 63)[1]).toBe("4 uur × € 75,00 · 9% btw · 18 dec 2026");
    expect(texts({ vatRate: null }, null, 63)[1]).toBe("4 uur × € 75,00 · geen btw · 18 dec 2026");
    expect(texts({ vatRate: null }, null, 0)[1]).toBe("4 uur × € 75,00 · 18 dec 2026");
  });

  it("calls a discount by its height and says when a description is missing", () => {
    const discount = { type: "discount", taskDescription: "", date: null, discountType: "percentage", discountValue: 10 } as const;
    expect(texts(discount)).toEqual(["Korting 10%", "", false]);
    expect(texts({ ...discount, taskDescription: "Vaste klant" })).toEqual(["Vaste klant", "Korting 10%", false]);
    expect(texts({ type: "travel_costs", taskDescription: " " })[0]).toBe("Reiskosten");
    expect(texts({ taskDescription: "" })).toEqual(["Omschrijving ontbreekt", "4 uur × € 75,00 · 18 dec", true]);
  });
});

describe("periodText", () => {
  it("gives one day, both ends of a period, or nothing while a line has no date", () => {
    expect(periodText({ dateService: null, lines: [line] })).toBe("18 dec 2026");
    expect(periodText({ dateService: null, lines: [line, { ...line, date: day(12, 3) }] })).toBe("3 dec 2026 – 18 dec 2026");
    expect(periodText({ dateService: day(11, 30), lines: [line] })).toBe("30 nov 2026");
    expect(periodText({ dateService: null, lines: [{ ...line, date: null }] })).toBe("");
  });
});
