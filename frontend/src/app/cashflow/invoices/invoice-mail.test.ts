import { describe, expect, it } from "bun:test";
import type { CashflowInvoiceFull } from "@/lib/api";
import { readRecipients } from "../recipients";
import { emailText } from "./email-text";
import { invoiceWarnings } from "./invoice-warnings";

const line: CashflowInvoiceFull["lines"][number] = {
  id: 1,
  invoiceId: 1,
  date: Date.UTC(2026, 10, 3),
  taskDescription: "Ontwerp",
  quantity: 4,
  unitPrice: 75,
  totalCost: 300,
  type: "hours",
  discountType: null,
  discountValue: null,
};

const invoice: CashflowInvoiceFull = {
  id: 1,
  invoiceNumber: "2026-014",
  name: null,
  status: "sent",
  dateCreated: Date.UTC(2026, 10, 5),
  dateService: null,
  paymentDueDate: Date.UTC(2026, 10, 19),
  datePaid: null,
  isKor: true,
  createdAt: "2026-11-05 10:00:00",
  mailedAt: null,
  remindedAt: null,
  changedAt: null,
  projectId: 1,
  projectName: "Nieuwe website",
  projectLocation: null,
  clientId: 1,
  clientName: "Voorbeeld BV",
  clientAddress: "Marktplein 5, 1000 AA Teststad",
  clientEmail: null,
  clientKvk: null,
  tradeNameId: 1,
  tradeNameDisplay: "Voorbeeldstudio",
  tradeNameAddress: "Dorpsstraat 1, 1234 AB Voorbeeldstad",
  tradeNameIban: "NL00 BANK 0000 0000 00",
  tradeNameKvk: null,
  tradeNameVat: null,
  lines: [line],
  total: 300,
};

describe("emailText", () => {
  it("announces an invoice with its subject and payment date", () => {
    const { subject, message } = emailText(invoice);
    expect(subject).toBe("Factuur 2026-014");
    expect(message).toContain("Hierbij ontvangt u factuur 2026-014 voor Nieuwe website");
    expect(message).toContain("19 november 2026");
    expect(message).toEndWith("Voorbeeldstudio");
  });

  it("writes a reminder once the invoice is overdue", () => {
    const { subject, message } = emailText({ ...invoice, status: "overdue" });
    expect(subject).toBe("Herinnering: factuur 2026-014");
    expect(message).toContain("19 november 2026");
    expect(message).not.toContain("Hierbij ontvangt u");
  });
});

describe("emailText for a special case", () => {
  it("says that a second mail replaces the first one", () => {
    const { subject, message } = emailText({ ...invoice, mailedAt: Date.UTC(2026, 10, 5) });
    expect(subject).not.toBe("Factuur 2026-014");
    expect(message).toContain("vervangt");
    expect(message).toContain("19 november 2026");
  });

  it("does not ask for money that is coming back or already came in", () => {
    const credit = emailText({ ...invoice, total: -250 }).message;
    expect(credit).toContain("€\u00a0250,00");
    expect(credit).not.toContain("€\u00a0-");
    expect(credit).not.toContain("uiterlijk");
    expect(emailText({ ...invoice, status: "paid" }).message).not.toContain("uiterlijk");
  });
});

describe("readRecipients", () => {
  it("accepts a name with the address, as mail programs write it", () => {
    expect(readRecipients("Voorbeeld BV <a@voorbeeld.nl>, b@voorbeeld.nl")).toBe("Voorbeeld BV <a@voorbeeld.nl>, b@voorbeeld.nl");
    for (const text of ["Voorbeeld <a@voorbeeld>", "Voorbeeld a@voorbeeld.nl", "<a@voorbeeld.nl"]) expect(readRecipients(text)).toBeNull();
  });

  it("accepts one or more addresses", () => {
    expect(readRecipients(" a@voorbeeld.nl ")).toBe("a@voorbeeld.nl");
    expect(readRecipients("a@voorbeeld.nl; b@voorbeeld.nl")).toBe("a@voorbeeld.nl, b@voorbeeld.nl");
  });

  it("refuses an empty field and a half address", () => {
    for (const text of ["", " , ", "a@voorbeeld", "a@voorbeeld.nl, b"]) expect(readRecipients(text)).toBeNull();
  });
});

describe("invoiceWarnings", () => {
  const texts = (over: Partial<CashflowInvoiceFull>) => invoiceWarnings({ ...invoice, ...over }).map((warning) => warning.text);

  it("has nothing to say about a complete invoice, also without a project or subject", () => {
    expect(texts({})).toEqual([]);
    expect(texts({ projectName: null, name: null })).toEqual([]);
  });

  it("names the sender, because the PDF would show a made-up company without one", () => {
    expect(texts({ tradeNameDisplay: null, tradeNameIban: null, tradeNameAddress: null })).toHaveLength(1);
    expect(texts({ tradeNameIban: null })[0]).toContain("IBAN");
  });

  it("says where each gap can be filled", () => {
    const warnings = invoiceWarnings({ ...invoice, tradeNameAddress: null, clientAddress: " ", dateCreated: null });
    expect(warnings.map((warning) => warning.where)).toEqual(["sender", "client", "invoice"]);
  });

  it("points at the line with a gap", () => {
    const [first, second, third] = texts({ lines: [line, { ...line, id: 2, date: null, taskDescription: " ", quantity: 0 }] });
    for (const text of [first, second, third]) expect(text).toContain("Regel 2");
  });

  it("needs no date on the lines when the invoice has one of its own", () => {
    expect(texts({ dateService: Date.UTC(2026, 10, 1), lines: [{ ...line, date: null }] })).toEqual([]);
  });

  it("asks for a value of a discount, not for a quantity or a date", () => {
    const discount = { ...line, id: 2, type: "discount" as const, date: null, quantity: 1, unitPrice: 0, discountValue: 0 };
    expect(texts({ lines: [line, discount] })).toHaveLength(1);
  });

  it("asks no description of travel costs and discounts, which say what they are", () => {
    const travel = { ...line, id: 2, type: "travel_costs" as const, taskDescription: "" };
    const discount = { ...line, id: 3, type: "discount" as const, taskDescription: "", discountType: "percentage" as const, discountValue: 10 };
    expect(texts({ lines: [line, travel, discount] })).toEqual([]);
  });

  it("warns that no btw is added once the KOR does not apply", () => {
    expect(texts({ isKor: false })).toHaveLength(1);
    expect(texts({ isKor: false, lines: [line, { ...line, id: 2, type: "service", taskDescription: "Btw 21%" }] })).toEqual([]);
  });
});
