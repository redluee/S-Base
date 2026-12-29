import { describe, expect, it } from "bun:test";
import type { CashflowInvoiceFull } from "@/lib/api";
import { emailText, readRecipients } from "./email-text";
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
  projectId: 1,
  projectName: "Nieuwe website",
  projectLocation: null,
  clientId: 1,
  clientName: "Voorbeeld BV",
  clientAddress: null,
  clientEmail: null,
  clientKvk: null,
  tradeNameId: 1,
  tradeNameDisplay: "Voorbeeldstudio",
  tradeNameAddress: null,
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

describe("readRecipients", () => {
  it("accepts one or more addresses", () => {
    expect(readRecipients(" a@voorbeeld.nl ")).toBe("a@voorbeeld.nl");
    expect(readRecipients("a@voorbeeld.nl; b@voorbeeld.nl")).toBe("a@voorbeeld.nl, b@voorbeeld.nl");
  });

  it("refuses an empty field and a half address", () => {
    for (const text of ["", " , ", "a@voorbeeld", "a@voorbeeld.nl, b"]) expect(readRecipients(text)).toBeNull();
  });
});

describe("invoiceWarnings", () => {
  it("has nothing to say about a complete invoice", () => {
    expect(invoiceWarnings(invoice)).toEqual([]);
  });

  it("names the sender, because the PDF would show a made-up company without one", () => {
    expect(invoiceWarnings({ ...invoice, tradeNameDisplay: null, tradeNameIban: null })).toHaveLength(1);
    expect(invoiceWarnings({ ...invoice, tradeNameIban: null })[0]).toContain("IBAN");
  });

  it("points at the line with a gap", () => {
    const [first, second] = invoiceWarnings({ ...invoice, lines: [line, { ...line, id: 2, taskDescription: " ", quantity: 0 }] });
    expect(first).toContain("Regel 2");
    expect(second).toContain("Regel 2");
  });

  it("asks for a value of a discount, not for a quantity", () => {
    const discount = { ...line, id: 2, type: "discount" as const, quantity: 1, unitPrice: 0, discountValue: 0 };
    expect(invoiceWarnings({ ...invoice, lines: [line, discount] })).toHaveLength(1);
  });
});
