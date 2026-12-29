import { describe, expect, it } from "bun:test";
import type { CashflowInvoiceSummary } from "@/lib/api";
import {
  describeLine,
  earlyPaymentHint,
  filterInvoices,
  INVOICE_FILTERS,
  invoiceHref,
  mailLabel,
  matchesStatus,
  openInvoices,
  paidIn,
  sortInvoices,
  statusDetail,
  yearOptions,
} from "./invoice-utils";

const day = (month: number, date: number, year = 2026) => Date.UTC(year, month - 1, date);

function invoice(id: number, over: Partial<CashflowInvoiceSummary> = {}): CashflowInvoiceSummary {
  const dateCreated = over.dateCreated === undefined ? day(1, id) : over.dateCreated;
  return {
    id,
    invoiceNumber: `2026-${String(id).padStart(3, "0")}`,
    name: null,
    status: "sent",
    dateCreated,
    dateService: null,
    paymentDueDate: day(2, id),
    datePaid: null,
    isKor: true,
    mailedAt: null,
    remindedAt: null,
    changedAt: null,
    lineText: "",
    projectId: null,
    projectName: null,
    clientId: 1,
    clientName: "Café Het Hoekje",
    tradeNameDisplay: null,
    createdAt: "2026-06-01 10:00:00",
    bookedAt: over.datePaid ?? dateCreated ?? day(6, 1),
    total: id * 100,
    ...over,
  };
}
const ids = (list: CashflowInvoiceSummary[]) => list.map((inv) => inv.id);

describe("invoiceHref", () => {
  it("opens drafts in the editor and every other status on the detail page", () => {
    expect(invoiceHref({ id: 7, status: "draft" })).toBe("/cashflow/invoices/new?edit=7");
    expect(invoiceHref({ id: 7, status: "sent" })).toBe("/cashflow/invoices/7");
    expect(invoiceHref({ id: 7, status: "paid" })).toBe("/cashflow/invoices/7");
    expect(invoiceHref({ id: 7, status: "overdue" })).toBe("/cashflow/invoices/7");
  });
});

describe("filterInvoices", () => {
  const list = [
    invoice(1, { projectId: 4, projectName: "Nieuwe website", total: 742.5 }),
    invoice(2, { clientId: 2, clientName: "Fietsen Jansen" }),
    invoice(3, { datePaid: day(1, 3, 2027), status: "paid" }),
  ];
  const find = (over: Partial<typeof INVOICE_FILTERS>) => ids(filterInvoices(list, { ...INVOICE_FILTERS, ...over }));

  it("searches number, client, project and amount, without accents and in any order", () => {
    expect(find({ q: "2026-002" })).toEqual([2]);
    expect(find({ q: "cafe website" })).toEqual([1]);
    expect(find({ q: "jansen" })).toEqual([2]);
    expect(find({ q: "742,50" })).toEqual([1]);
    expect(find({ q: "bestaat niet" })).toEqual([]);
  });

  it("combines client and project", () => {
    expect(find({ clientId: "1" })).toEqual([1, 3]);
    expect(find({ clientId: "1", projectId: "4" })).toEqual([1]);
  });

  it("finds an invoice in the year on it, and a payment in the year it came in", () => {
    expect(find({ year: "2026" })).toEqual([1, 2, 3]);
    expect(find({ year: "2027" })).toEqual([]);
    expect(find({ year: paidIn(2027) })).toEqual([3]);
    expect(find({ year: paidIn(2026) })).toEqual([]);
    expect(yearOptions(list, "")).toEqual({ dated: [2026], paid: [2027] });
    expect(yearOptions(list, paidIn(2024))).toEqual({ dated: [2026], paid: [2027, 2024] });
    expect(yearOptions(list, "2023")).toEqual({ dated: [2026, 2023], paid: [2027] });
  });
});

describe("matchesStatus", () => {
  it("counts overdue invoices as open", () => {
    expect(matchesStatus("overdue", "open")).toBe(true);
    expect(matchesStatus("sent", "open")).toBe(true);
    expect(matchesStatus("sent", "sent")).toBe(true);
    expect(matchesStatus("sent", "overdue")).toBe(false);
    expect(matchesStatus("paid", "open")).toBe(false);
    expect(matchesStatus("draft", "")).toBe(true);
  });
});

describe("mailLabel", () => {
  it("tells a first mail, another one and a reminder apart", () => {
    const labels = [
      invoice(1, { status: "draft" }),
      invoice(1),
      invoice(1, { mailedAt: day(1, 1) }),
      invoice(1, { status: "overdue", mailedAt: day(1, 1) }),
    ].map(mailLabel);
    expect(new Set(labels).size).toBe(4);
    expect(mailLabel(invoice(1, { status: "overdue", total: -10 }))).toBe(labels[1]);
  });
});

describe("earlyPaymentHint", () => {
  it("only speaks up for a payment before the date on the invoice", () => {
    expect(earlyPaymentHint("2026-01-09", day(1, 10))).toContain("10 januari 2026");
    expect(earlyPaymentHint("2026-01-10", day(1, 10))).toBe("");
    expect(earlyPaymentHint("", day(1, 10))).toBe("");
    expect(earlyPaymentHint("2026-01-09", null)).toBe("");
  });
});

describe("sortInvoices", () => {
  it("sorts on the invoice date that is shown, not on when it was typed in", () => {
    const list = [
      invoice(1, { dateCreated: day(3, 1), createdAt: "2026-05-01 10:00:00" }),
      invoice(2, { dateCreated: day(4, 1), createdAt: "2026-04-01 10:00:00" }),
      invoice(3, { dateCreated: null, createdAt: "2026-12-01 10:00:00" }),
    ];
    expect(ids(sortInvoices(list, { sortBy: "date", sortOrder: "desc" }))).toEqual([3, 2, 1]);
    expect(ids(sortInvoices(list, { sortBy: "date", sortOrder: "asc" }))).toEqual([1, 2, 3]);
  });

  it("keeps invoices without a due date last in both directions", () => {
    const list = [invoice(1, { paymentDueDate: null }), invoice(2), invoice(3)];
    expect(ids(sortInvoices(list, { sortBy: "dueDate", sortOrder: "asc" }))).toEqual([2, 3, 1]);
    expect(ids(sortInvoices(list, { sortBy: "dueDate", sortOrder: "desc" }))).toEqual([3, 2, 1]);
  });

  it("sorts numbers, clients and totals", () => {
    const list = [
      invoice(1, { invoiceNumber: "2026-10", clientName: "B", total: 5 }),
      invoice(2, { invoiceNumber: "2026-9", clientName: "A", total: 9 }),
    ];
    expect(ids(sortInvoices(list, { sortBy: "number", sortOrder: "asc" }))).toEqual([2, 1]);
    expect(ids(sortInvoices(list, { sortBy: "client", sortOrder: "asc" }))).toEqual([2, 1]);
    expect(ids(sortInvoices(list, { sortBy: "total", sortOrder: "desc" }))).toEqual([2, 1]);
  });
});

describe("statusDetail", () => {
  const now = new Date("2026-02-10T09:00:00Z");
  const detail = (due: number | null) => statusDetail(invoice(1, { status: "sent", paymentDueDate: due }), now);

  it("counts calendar days to and past the due date", () => {
    expect(detail(day(2, 5))).toBe("5 dagen");
    expect(detail(day(2, 9))).toBe("1 dag");
    expect(detail(day(2, 10))).toBe("vandaag betalen");
    expect(detail(day(2, 11))).toBe("nog tot morgen");
    expect(detail(day(2, 18))).toBe("nog 8 dagen");
    expect(detail(null)).toBe("");
  });

  it("gives the payment date of a paid invoice and nothing for a draft", () => {
    expect(statusDetail(invoice(1, { status: "paid", datePaid: day(1, 14) }), now)).toBe("14 jan 2026");
    expect(statusDetail(invoice(1, { status: "draft" }), now)).toBe("");
  });
});

describe("openInvoices", () => {
  it("puts the longest overdue invoice first and leaves paid ones and drafts out", () => {
    const list = [
      invoice(1, { paymentDueDate: null }),
      invoice(2, { paymentDueDate: day(3, 1) }),
      invoice(3, { paymentDueDate: day(1, 1), status: "overdue" }),
      invoice(4, { status: "paid" }),
      invoice(5, { status: "draft" }),
    ];
    expect(ids(openInvoices(list))).toEqual([3, 2, 1]);
  });
});

describe("describeLine", () => {
  const line = { type: "hours" as const, quantity: 7.5, unitPrice: 75, discountType: null, discountValue: null };
  const plain = (text: string) => text.replace(/\s/g, " ");

  it("shows how the amount came about", () => {
    expect(plain(describeLine(line))).toBe("7,5 uur × € 75,00");
    expect(plain(describeLine({ ...line, type: "travel_costs", quantity: 40, unitPrice: 0.23 }))).toBe("40 km × € 0,23");
    expect(plain(describeLine({ ...line, type: "service", quantity: 1, unitPrice: 500 }))).toBe("1 × € 500,00");
    expect(describeLine({ ...line, type: "discount", discountType: "percentage", discountValue: 12.5 })).toBe("Korting 12,5%");
    expect(plain(describeLine({ ...line, type: "discount", discountType: "amount", discountValue: 50 }))).toBe("Korting € 50,00");
  });
});
