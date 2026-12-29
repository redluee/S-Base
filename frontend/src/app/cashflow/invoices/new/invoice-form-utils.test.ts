import { describe, expect, it } from "bun:test";
import {
  formFingerprint,
  type InvoiceLine,
  type InvoiceValues,
  isBlankLine,
  invoiceOf,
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
    const preview = invoiceOf({ ...values, invoiceNumber: " 2026-040 " }, lines, { id: 0, paymentDueDate: null });
    expect(preview.lines.map((l) => l.totalCost)).toEqual([150, -15]);
    expect(preview).toMatchObject({ invoiceNumber: "2026-040", total: 135, clientName: "", tradeNameDisplay: null });
  });
});

describe("linesOf", () => {
  it("lets the rate of the client follow another client, and keeps an agreed price", () => {
    const saved = { id: 1, invoiceId: 1, date: null, taskDescription: "Werk", quantity: 2, totalCost: 0, discountType: null, discountValue: null };
    const lines = linesOf([{ ...saved, type: "hours", unitPrice: 75 }, { ...saved, id: 2, type: "hours", unitPrice: 60 }], 75);
    expect(withClientRate(lines, 90).map((l) => l.unitPrice)).toEqual([90, 60]);
  });

  it("keeps a line that was free of charge free, also when the client has no rate or a rate of zero", () => {
    const free = { id: 1, invoiceId: 1, date: null, taskDescription: "Garantie", quantity: 2, unitPrice: 0, totalCost: 0, type: "hours" as const, discountType: null, discountValue: null };
    for (const rate of [75, null, 0]) expect(withClientRate(linesOf([free], rate), 90)[0].unitPrice).toBe(0);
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
