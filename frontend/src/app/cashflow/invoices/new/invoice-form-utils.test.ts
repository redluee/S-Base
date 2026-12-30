import { describe, expect, it } from "bun:test";
import type { CashflowInvoiceFull } from "@/lib/api";
import {
  formFingerprint,
  type InvoiceLine,
  type InvoiceValues,
  isBlankLine,
  invoiceOf,
  turnoverBeforeInvoice,
  lineAmounts,
  linesOf,
  newLine,
  nextLine,
  toDate,
  toInvoiceInput,
  toTs,
  usualSender,
  withClientRate,
  withLineType,
} from "./invoice-form-utils";

const line = (over: Partial<InvoiceLine> = {}): InvoiceLine => ({ ...newLine(75), taskDescription: "Werk", ...over });
const typed = (unitPrice: number): Partial<InvoiceLine> => ({ unitPrice, typedPrice: true });

const values: InvoiceValues = {
  clientId: 3,
  projectId: "",
  tradeNameId: "",
  invoiceNumber: " 2026-014 ",
  name: "",
  dateCreated: "2026-11-05",
  dateService: "2026-11-01",
  automaticPeriod: true,
  status: "sent",
  datePaid: "2026-11-20",
  isKor: true,
};

describe("invoice form dates", () => {
  it("round-trips a calendar date through its stored timestamp", () => {
    expect(toDate(toTs("2026-03-29"))).toBe("2026-03-29");
  });

  it("shows a moment just after midnight on the day it was here", () => {
    expect(toDate(Date.parse("2026-12-31T23:30:00Z"))).toBe("2027-01-01");
    expect(toDate(Date.parse("2026-07-01T22:15:00Z"))).toBe("2026-07-02");
  });
});

describe("blank lines", () => {
  it("recognises a line that only holds the rate of the client", () => {
    expect(isBlankLine(newLine(75))).toBe(true);
    expect(isBlankLine(newLine(null))).toBe(true);
    expect(isBlankLine(line())).toBe(false);
    expect(isBlankLine({ ...newLine(75), quantity: 2 })).toBe(false);
    expect(isBlankLine({ ...newLine(null), type: "service", ...typed(500) })).toBe(false);
    expect(isBlankLine({ ...newLine(null), type: "discount", discountValue: 10 })).toBe(false);
  });

  it("sees a line that only took over a date as blank", () => {
    expect(isBlankLine({ ...newLine(75), date: "2026-11-01" })).toBe(true);
  });

  it("counts a price that was typed, also without anything else", () => {
    const lines = [{ ...newLine(75), ...typed(100) }];
    expect(lineAmounts(lines)).toEqual([100]);
    expect(toInvoiceInput(values, lines).lines).toHaveLength(1);
  });

  it("does not charge or save them", () => {
    const lines = [line({ quantity: 2 }), newLine(75), line({ type: "discount", discountValue: 10 })];
    expect(lineAmounts(lines)).toEqual([150, 0, -15]);
    expect(toInvoiceInput(values, lines).lines).toHaveLength(2);
  });
});

describe("nextLine", () => {
  it("takes over the date of the last line, and the rate of the client", () => {
    const lines = [line({ date: "2026-11-01" }), line({ date: "2026-11-03", quantity: 2 })];
    expect(nextLine(lines, 80)).toMatchObject({ date: "2026-11-03", unitPrice: 80, quantity: "", taskDescription: "" });
    expect(nextLine([], null).date).toBe("");
  });
});

describe("usualSender", () => {
  const one = [{ id: 7 }];
  const two = [{ id: 7 }, { id: 8 }];
  it("takes the trade name of the project, then the one this client had last", () => {
    expect(usualSender(two, { lastTradeNameId: 7 }, { tradeNameId: 8 })).toBe(8);
    expect(usualSender(two, { lastTradeNameId: 7 }, { tradeNameId: null })).toBe(7);
    expect(usualSender(two, { lastTradeNameId: 7 }, undefined)).toBe(7);
  });

  it("takes the only trade name there is, and never guesses between two", () => {
    expect(usualSender(one, undefined, undefined)).toBe(7);
    expect(usualSender(one, { lastTradeNameId: null }, { tradeNameId: null })).toBe(7);
    expect(usualSender(two, { lastTradeNameId: null }, undefined)).toBe("");
    expect(usualSender([], undefined, undefined)).toBe("");
  });
});

describe("toInvoiceInput", () => {
  it("leaves out what does not apply", () => {
    const input = toInvoiceInput(values, [line({ quantity: 2 })]);
    expect(input).toMatchObject({ invoiceNumber: "2026-014", projectId: null, name: null, dateService: null, datePaid: null });
    expect(toInvoiceInput({ ...values, status: "paid", automaticPeriod: false }, [])).toMatchObject({
      datePaid: Date.UTC(2026, 10, 20),
      dateService: Date.UTC(2026, 10, 1),
    });
  });
});

describe("withClientRate", () => {
  it("never replaces a price that was typed, also when it equals a rate", () => {
    const lines = [line(typed(120)), line({ unitPrice: "" }), line(), line(typed(75))];
    expect(withClientRate(lines, 90).map((l) => l.unitPrice)).toEqual([120, 90, 90, 75]);
  });

  it("only touches lines with hours, and clears the old rate when the new client has none", () => {
    const lines = [line({ type: "travel_costs", unitPrice: "" }), line()];
    expect(withClientRate(lines, null).map((l) => l.unitPrice)).toEqual(["", ""]);
  });
});

describe("withLineType", () => {
  it("does not use the hourly rate as the price of a kilometre", () => {
    expect(withLineType(line(), "travel_costs", 75).unitPrice).toBe("");
    expect(withLineType(line(typed(0.23)), "travel_costs", 75).unitPrice).toBe(0.23);
  });

  it("brings the rate back when the line becomes hours again", () => {
    expect(withLineType(line({ type: "travel_costs", unitPrice: "" }), "hours", 75).unitPrice).toBe(75);
    expect(withLineType(line({ type: "service", ...typed(500) }), "hours", 75).unitPrice).toBe(500);
  });
});

describe("invoiceOf", () => {
  it("shows what would be saved: the amounts per line, without the blank ones", () => {
    const lines = [line({ quantity: 2 }), { ...newLine(75) }, line({ type: "discount", discountValue: 10 })];
    const preview = invoiceOf({ ...values, invoiceNumber: " 2026-040 " }, lines, { id: 0, paymentDueDate: null, turnoverBefore: 500 });
    expect(preview.lines.map((l) => l.totalCost)).toEqual([150, -15]);
    expect(preview).toMatchObject({ invoiceNumber: "2026-040", total: 135, vatTotal: 0, turnoverBefore: 500, clientName: "", tradeNameDisplay: null });
  });

  it("adds the btw per rate, and forgets the rates with the KOR", () => {
    const lines = [line({ quantity: 2 }), line({ quantity: 1, vatRate: 9 })];
    const withVat = invoiceOf({ ...values, isKor: false }, lines, { id: 0, paymentDueDate: null, turnoverBefore: 500 });
    expect(withVat).toMatchObject({ vatTotal: 38.25, total: 263.25 });
    expect(toInvoiceInput({ ...values, isKor: false }, lines).lines?.map((l) => l.vatRate)).toEqual([21, 9]);
    expect(toInvoiceInput(values, lines).lines?.map((l) => l.vatRate)).toEqual([null, null]);
  });
});

describe("linesOf", () => {
  it("lets the rate of the client follow another client, and keeps an agreed price", () => {
    const saved = { id: 1, invoiceId: 1, date: null, taskDescription: "Werk", quantity: 2, totalCost: 0, discountType: null, discountValue: null, vatRate: null };
    const lines = linesOf({ isKor: true, lines: [{ ...saved, type: "hours", unitPrice: 75 }, { ...saved, id: 2, type: "hours", unitPrice: 60 }] }, 75);
    expect(withClientRate(lines, 90).map((l) => l.unitPrice)).toEqual([90, 60]);
  });

  it("keeps a line that was free of charge free, also when the client has no rate or a rate of zero", () => {
    const free = { id: 1, invoiceId: 1, date: null, taskDescription: "Garantie", quantity: 2, unitPrice: 0, totalCost: 0, type: "hours" as const, discountType: null, discountValue: null, vatRate: null };
    for (const rate of [75, null, 0]) expect(withClientRate(linesOf({ isKor: true, lines: [free] }, rate), 90)[0].unitPrice).toBe(0);
  });
});

describe("the btw of lines", () => {
  const saved = { id: 1, invoiceId: 1, date: null, taskDescription: "Werk", quantity: 1, unitPrice: 75, totalCost: 75, type: "hours" as const, discountType: null, discountValue: null };

  it("starts at the usual rate and follows the line above", () => {
    expect(newLine(75).vatRate).toBe(21);
    expect(nextLine([], 75).vatRate).toBe(21);
    expect(nextLine([line({ vatRate: 9 })], 75).vatRate).toBe(9);
    expect(nextLine([line({ vatRate: null })], 75).vatRate).toBeNull();
  });

  it("keeps what was saved, and starts at the usual rate when the KOR goes off", () => {
    const rates = (isKor: boolean) => linesOf({ isKor, lines: [{ ...saved, vatRate: null }] }, 75)[0].vatRate;
    expect(rates(false)).toBeNull();
    expect(rates(true)).toBe(21);
  });
});

describe("turnoverBeforeInvoice", () => {
  const kor = { usesKor: true, isChosen: true, isActive: true, differentDrafts: 0, years: [{ year: 2025, turnover: 500 }, { year: 2026, turnover: 12_000 }], notice: null };
  const saved = { isKor: true, status: "sent", dateCreated: Date.UTC(2026, 10, 5), total: 2000, vatTotal: 0, turnoverBefore: 9000 } as CashflowInvoiceFull;

  it("counts everything of that year for a new invoice or a draft", () => {
    expect(turnoverBeforeInvoice(kor, "2026-11-05", null)).toBe(12_000);
    expect(turnoverBeforeInvoice(kor, "2025-11-05", null)).toBe(500);
    expect(turnoverBeforeInvoice(kor, "2027-01-05", null)).toBe(0);
    expect(turnoverBeforeInvoice(kor, "2026-11-05", { ...saved, status: "draft" })).toBe(12_000);
  });

  it("does not count a sent invoice twice, nor what came after it", () => {
    expect(turnoverBeforeInvoice(kor, "2026-11-05", saved)).toBe(9000);
    expect(turnoverBeforeInvoice(kor, "2026-11-20", saved)).toBe(10_000);
    expect(turnoverBeforeInvoice(kor, "2025-11-05", saved)).toBe(500);
  });
});

describe("formFingerprint", () => {
  it("ignores blank lines and sees every other change", () => {
    const lines = [line()];
    const saved = formFingerprint(values, lines);
    expect(formFingerprint(values, [...lines, newLine(75)])).toBe(saved);
    expect(formFingerprint({ ...values, name: "Extra" }, lines)).not.toBe(saved);
    expect(formFingerprint(values, [line({ quantity: 3 })])).not.toBe(saved);
  });

  it("counts the date of payment only while the invoice is paid", () => {
    const later = { ...values, datePaid: "2026-11-25" };
    expect(formFingerprint(later, [])).toBe(formFingerprint(values, []));
    expect(formFingerprint({ ...later, status: "paid" }, [])).not.toBe(formFingerprint({ ...values, status: "paid" }, []));
  });
});
