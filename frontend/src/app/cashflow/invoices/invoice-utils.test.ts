import { describe, expect, it } from "bun:test";
import type { CashflowInvoiceSummary } from "@/lib/api";
import {
  describeLine,
  earlyPaymentHint,
  filterInvoices,
  INVOICE_FILTERS,
  invoiceHref,
  invoiceLine,
  invoiceGroups,
  invoiceMoment,
  invoiceWork,
  matchesStatus,
  openInvoices,
  paidIn,
  paymentNote,
  rowsInView,
  sortInvoices,
  sortOf,
  statusDetail,
  statusNote,
  statusOf,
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

  it("searches what was done, as it is on the lines", () => {
    const lines = [invoice(1, { lineText: "Productfoto's bewerken Reiskosten" }), invoice(2, { lineText: "Advies" })];
    expect(ids(filterInvoices(lines, { ...INVOICE_FILTERS, q: "bewerken" }))).toEqual([1]);
    expect(ids(filterInvoices(lines, { ...INVOICE_FILTERS, q: "hoekje advies" }))).toEqual([2]);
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

describe("searching on a date", () => {
  const list = [
    invoice(1, { dateCreated: day(12, 20) }),
    invoice(2, { dateCreated: day(12, 2), clientName: "Bakkerij Voorbeeld" }),
    invoice(3, { dateCreated: day(3, 20) }),
    invoice(4, { dateCreated: day(12, 20, 2025), invoiceNumber: "2025-004" }),
    invoice(5, { dateCreated: null, createdAt: "2026-12-20 10:00:00" }),
  ];
  const find = (q: string) => ids(filterInvoices(list, { ...INVOICE_FILTERS, q }));

  it("finds the day the way the row shows it, and not every invoice with those figures", () => {
    for (const q of ["20 dec", "20 dec.", "20 December"]) expect(find(q)).toEqual([1, 4]);
    expect(find("2 dec")).toEqual([2]);
    expect(find("20 mrt")).toEqual([3]);
  });

  it("finds a date in figures, with or without the year", () => {
    for (const q of ["20-12-2026", "20/12/2026", "20-12-26"]) expect(find(q)).toEqual([1]);
    expect(find("20-12")).toEqual([1, 4]);
    expect(find("20 dec 2025")).toEqual([4]);
    expect(find("20-13-2026")).toEqual([]);
  });

  it("finds a month, with a draft that was made in it", () => {
    expect(find("december 2026")).toEqual([1, 2, 5]);
    expect(find("dec")).toEqual([1, 2, 4, 5]);
  });

  it("finds a date in the lines only when it is written there like that", () => {
    const lines = [invoice(1, { dateCreated: day(1, 5), invoiceNumber: "2026-020", lineText: "Onderhoud december 2025" })];
    const inLines = (q: string) => filterInvoices(lines, { ...INVOICE_FILTERS, q }).length;
    expect([inLines("december 2025"), inLines("onderhoud dec"), inLines("20 dec"), inLines("december 2026")]).toEqual([1, 1, 0, 0]);
  });

  it("combines a date with other words", () => {
    expect(find("bakkerij december 2026")).toEqual([2]);
    expect(find("december 2026 hoekje")).toEqual([1, 5]);
    expect(find("bakkerij 20 dec")).toEqual([]);
  });

  it("still finds a name that looks like a month", () => {
    const names = [invoice(1, { dateCreated: day(6, 1), clientName: "Mei & Zonen" }), invoice(2, { dateCreated: day(6, 2) })];
    expect(ids(filterInvoices(names, { ...INVOICE_FILTERS, q: "mei" }))).toEqual([1]);
    expect(ids(filterInvoices(names, { ...INVOICE_FILTERS, q: "mei zonen" }))).toEqual([1]);
  });
});

describe("invoiceGroups", () => {
  const list = [
    invoice(1, { dateCreated: day(12, 20), total: 0.1 }),
    invoice(2, { dateCreated: null, createdAt: "2026-12-01 10:00:00", total: 0.2 }),
    invoice(3, { dateCreated: day(11, 5), total: 40 }),
    invoice(4, { dateCreated: day(11, 1), total: 2 }),
    invoice(5, { dateCreated: day(10, 1), total: 7 }),
  ];

  it("keeps the order and adds up each month", () => {
    expect(invoiceGroups(list, 50).map(({ month, total, invoices }) => [month, total, ids(invoices)])).toEqual([
      ["2026-12", 0.3, [1, 2]],
      ["2026-11", 42, [3, 4]],
      ["2026-10", 7, [5]],
    ]);
  });

  it("counts a whole month while only a part of it is in view, and leaves later months out", () => {
    expect(invoiceGroups(list, 3).map(({ month, total, invoices }) => [month, total, ids(invoices)])).toEqual([
      ["2026-12", 0.3, [1, 2]],
      ["2026-11", 42, [3]],
    ]);
    expect(invoiceGroups(list, 2)).toHaveLength(1);
    expect(invoiceGroups([], 50)).toEqual([]);
  });

  it("puts drafts first in a group of their own, so every total is the sum of its rows", () => {
    const draft = invoice(6, { status: "draft", dateCreated: day(11, 20), total: 990 });
    expect(invoiceGroups([...list.slice(0, 2), draft, ...list.slice(2)], 50).map(({ month, total, invoices }) => [month, total, ids(invoices)])).toEqual([
      [null, 990, [6]],
      ["2026-12", 0.3, [1, 2]],
      ["2026-11", 42, [3, 4]],
      ["2026-10", 7, [5]],
    ]);
    expect(invoiceGroups([draft, ...list], 2).map(({ month, invoices }) => [month, ids(invoices)])).toEqual([[null, [6]], ["2026-12", [1]]]);
  });

  it("puts an invoice in the month it has in the Netherlands", () => {
    expect(invoiceGroups([invoice(1, { dateCreated: Date.UTC(2026, 10, 30, 23, 30) })], 50)[0]?.month).toBe("2026-12");
  });
});

describe("the address", () => {
  it("falls back on what is usual when it holds something unknown", () => {
    expect([rowsInView(""), rowsInView("100"), rowsInView("7"), rowsInView("-1"), rowsInView("alles"), rowsInView("50.5")]).toEqual([
      50, 100, 50, 50, 50, 50,
    ]);
    expect(sortOf({ sortBy: "total", sortOrder: "asc" }).label).toBe("cashflow.sort.lowest");
    expect(sortOf({ sortBy: "total", sortOrder: "" })).toEqual(sortOf(INVOICE_FILTERS));
    expect([statusOf({ status: "sent" }), statusOf({ status: "paid" }), statusOf({ status: "kwijt" })]).toEqual(["open", "paid", ""]);
  });
});

describe("the text of a row", () => {
  it("has the number and the day, or says that there is no date", () => {
    expect(invoiceLine(invoice(22, { dateCreated: day(12, 20) }), "inMonth")).toBe("2026-022 · 20 dec");
    expect(invoiceLine(invoice(24, { dateCreated: null }), "inMonth")).toBe("2026-024 · zonder datum");
  });

  it("says the year without a heading, and when to pay once that is the order", () => {
    const inv = invoice(22, { dateCreated: day(12, 20), paymentDueDate: day(12, 30) });
    const line = (rowDate: "invoice" | "due", now: string) => invoiceLine(inv, rowDate, new Date(now));
    expect(line("invoice", "2026-12-28T09:00:00Z")).toBe("2026-022 · 20 dec");
    expect(line("invoice", "2027-01-02T09:00:00Z")).toBe("2026-022 · 20 dec 2026");
    expect(line("due", "2026-12-28T09:00:00Z")).toBe("2026-022 · uiterlijk 30 dec");
    expect(invoiceLine(invoice(24, { dateCreated: null, paymentDueDate: null }), "due")).toBe("2026-024 · zonder datum");
  });

  it("has the status in a word, and how late an overdue invoice is", () => {
    const now = new Date("2026-02-10T09:00:00Z");
    const note = (over: Partial<CashflowInvoiceSummary>) => statusNote(invoice(1, over), now);
    expect(note({ status: "draft" })).toBe("Concept");
    expect(note({ status: "sent", paymentDueDate: day(2, 18) })).toBe("Openstaand");
    expect(note({ status: "paid" })).toBe("Betaald");
    expect(note({ status: "overdue", paymentDueDate: day(1, 24) })).toBe("17 dagen te laat");
    expect(note({ status: "overdue", paymentDueDate: day(2, 9) })).toBe("1 dag te laat");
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

describe("the columns of a desktop row", () => {
  it("say when to pay, or when that was done, and nothing for a draft", () => {
    expect(paymentNote(invoice(1))).toBe("uiterlijk 1 feb");
    expect(paymentNote(invoice(1, { status: "paid", datePaid: day(1, 20) }))).toBe("betaald 20 jan");
    expect(paymentNote(invoice(1, { status: "paid" }))).toBe("");
    expect(paymentNote(invoice(1, { status: "draft" }))).toBe("");
  });

  it("say what the work was: its project and its own name", () => {
    expect(invoiceWork(invoice(1, { projectName: "Website", name: "Januari" }))).toBe("Website · Januari");
    expect(invoiceWork(invoice(1, { name: "Januari" }))).toBe("Januari");
  });
});

describe("a draft that is planned for next year", () => {
  const planned = invoice(1, { status: "draft", dateCreated: null, dateService: day(2, 1, 2027) });

  it("is in the year of its work while it has no invoice date", () => {
    expect(invoiceMoment(planned)).toBe(day(2, 1, 2027));
    expect(yearOptions([invoice(2), planned], "")).toEqual({ dated: [2027, 2026], paid: [] });
    expect(filterInvoices([invoice(2), planned], { ...INVOICE_FILTERS, year: "2027" })).toEqual([planned]);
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
