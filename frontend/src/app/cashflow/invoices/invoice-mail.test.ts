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
  vatRate: null,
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
  vatTotal: 0,
  turnoverBefore: 0,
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

const now = new Date("2026-11-10T09:00:00Z");
const later = new Date("2026-12-10T09:00:00Z");
const mailedAt = Date.UTC(2026, 10, 5);
const changed = { mailedAt, changedAt: Date.UTC(2026, 10, 6) };

describe("emailText", () => {
  it("announces an invoice with its subject and payment date", () => {
    const { subject, message } = emailText(invoice, false, now);
    expect(subject).toBe("Factuur 2026-014");
    expect(message).toContain("Hierbij ontvangt u factuur 2026-014 voor Nieuwe website");
    expect(message).toContain("uiterlijk 19 november 2026");
    expect(message).toEndWith("Voorbeeldstudio");
  });

  it("writes a reminder only when that is asked", () => {
    const late = { ...invoice, status: "overdue" as const, mailedAt };
    const { subject, message } = emailText(late, true, later);
    expect(subject).toBe("Herinnering: factuur 2026-014");
    expect(message).toContain("De uiterste betaaldatum was 19 november 2026");
    expect(message).not.toContain("Hierbij ontvangt u");
    expect(message).not.toContain("vervangt");

    const again = emailText(late, false, later);
    expect(again.subject).toBe("Factuur 2026-014");
    expect(again.message).toContain("Hierbij ontvangt u");
    expect(again.message).toContain("De uiterste betaaldatum was 19 november 2026");
    expect(again.message).not.toContain("uiterlijk");
  });

  it("asks for payment on the last day itself, and says that it was the last day after that", () => {
    expect(emailText(invoice, false, new Date("2026-11-19T22:30:00Z")).message).toContain("uiterlijk 19 november 2026");
    expect(emailText(invoice, false, new Date("2026-11-19T23:30:00Z")).message).not.toContain("uiterlijk");
  });
});

describe("emailText for a special case", () => {
  it("says that a mail replaces the earlier version only when the invoice was changed since", () => {
    expect(emailText({ ...invoice, mailedAt }, false, now)).toEqual(emailText(invoice, false, now));
    expect(emailText({ ...invoice, changedAt: mailedAt }, false, now)).toEqual(emailText(invoice, false, now));

    const { subject, message } = emailText({ ...invoice, ...changed }, false, now);
    expect(subject).not.toBe("Factuur 2026-014");
    expect(message).toContain("vervangt");
    expect(message).toContain("19 november 2026");
    expect(emailText({ ...invoice, ...changed, status: "overdue" }, true, later).message).toContain("vervangt");
  });

  it("is not a new version any more once the changed invoice was mailed", () => {
    const sentAgain = { ...invoice, ...changed, mailedAt: Date.UTC(2026, 10, 7) };
    expect(emailText(sentAgain, false, now).message).not.toContain("vervangt");
  });

  it("does not ask for money that is coming back or already came in", () => {
    const credit = emailText({ ...invoice, total: -250 }, false, now).message;
    expect(credit).toContain("€\u00a0250,00");
    expect(credit).not.toContain("€\u00a0-");
    expect(credit).not.toContain("uiterlijk");
    expect(emailText({ ...invoice, status: "paid" }, false, now).message).not.toContain("uiterlijk");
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

  it("says that the e-mail address is missing too, but does not ask for it by itself", () => {
    expect(texts({ clientAddress: null, clientEmail: null })).toEqual(["Adres en e-mailadres van de klant ontbreken"]);
    expect(texts({ clientAddress: null, clientEmail: "a@voorbeeld.example" })).toEqual(["Adres van de klant ontbreekt"]);
    expect(texts({ clientEmail: null })).toEqual([]);
    // The invoice form looks for this key to mark the client.
    expect(invoiceWarnings({ ...invoice, clientAddress: null, clientEmail: null })[0]?.key).toBe("cashflow.missing.clientAddress");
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

  it("asks for a rate or a reason when there is no btw on a line without the KOR", () => {
    expect(texts({ isKor: false })).toHaveLength(1);
    expect(texts({ isKor: false, lines: [{ ...line, vatRate: 0 }] })).toEqual([]);
    expect(texts({ isKor: false, lines: [{ ...line, taskDescription: "Ontwerp, btw verlegd" }] })).toEqual([]);
    expect(texts({ isKor: false, lines: [line, { ...line, id: 2, type: "service", taskDescription: "Btw 21%" }] })).toEqual([]);
  });

  it("asks for the btw number of the sender only when btw is charged", () => {
    const charged = { isKor: false, lines: [{ ...line, vatRate: 21 as const }], vatTotal: 63, total: 363 };
    expect(texts(charged)).toEqual(["Btw-nummer van je handelsnaam ontbreekt"]);
    expect(texts({ ...charged, tradeNameVat: "NL000000000B00" })).toEqual([]);
  });

  it("warns on the invoice that goes over the limit of the KOR", () => {
    expect(texts({ turnoverBefore: 19_700 })).toEqual([]);
    expect(texts({ turnoverBefore: 19_700.01 })).toHaveLength(1);
    expect(texts({ turnoverBefore: 25_000, isKor: false, lines: [{ ...line, vatRate: 0 }] })).toEqual([]);
  });
});
