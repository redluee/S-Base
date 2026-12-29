import { describe, expect, it } from "bun:test";
import {
  formFingerprint,
  type InvoiceLine,
  type InvoiceValues,
  isBlankLine,
  lineAmounts,
  newLine,
  toDate,
  toInvoiceInput,
  toTs,
  withClientRate,
  withLineType,
} from "./invoice-form-utils";

const line = (over: Partial<InvoiceLine> = {}): InvoiceLine => ({ ...newLine(75), taskDescription: "Werk", ...over });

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
    expect(isBlankLine({ ...newLine(null), type: "service", unitPrice: 500 })).toBe(false);
    expect(isBlankLine({ ...newLine(null), type: "discount", discountValue: 10 })).toBe(false);
  });

  it("does not charge or save them", () => {
    const lines = [line({ quantity: 2 }), newLine(75), line({ type: "discount", discountValue: 10 })];
    expect(lineAmounts(lines)).toEqual([150, 0, -15]);
    expect(toInvoiceInput(values, lines).lines).toHaveLength(2);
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
  it("never replaces a price that was typed", () => {
    const lines = [line({ unitPrice: 120 }), line({ unitPrice: "" }), line({ unitPrice: 75 })];
    expect(withClientRate(lines, 75, 90).map((l) => l.unitPrice)).toEqual([120, 90, 90]);
  });

  it("only touches lines with hours, and clears the old rate when the new client has none", () => {
    const lines = [line({ type: "travel_costs", unitPrice: "" }), line({ unitPrice: 75 })];
    expect(withClientRate(lines, 75, null).map((l) => l.unitPrice)).toEqual(["", ""]);
  });
});

describe("withLineType", () => {
  it("does not use the hourly rate as the price of a kilometre", () => {
    expect(withLineType(line({ unitPrice: 75 }), "travel_costs", 75).unitPrice).toBe("");
    expect(withLineType(line({ unitPrice: 0.23 }), "travel_costs", 75).unitPrice).toBe(0.23);
  });

  it("brings the rate back when the line becomes hours again", () => {
    expect(withLineType(line({ type: "travel_costs", unitPrice: "" }), "hours", 75).unitPrice).toBe(75);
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
});
