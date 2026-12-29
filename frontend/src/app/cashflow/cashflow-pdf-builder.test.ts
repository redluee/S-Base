import { lineTotals, sumAmounts, vatTotal } from "@backend/shared/cashflow";
import { describe, expect, it } from "bun:test";
import { getDocument } from "pdfjs-dist/legacy/build/pdf.mjs";
import type { CashflowInvoiceFull } from "@/lib/api";
import { buildInvoicePDFBlob } from "./cashflow-pdf-builder";

const DAY = 86_400_000;
const LONG = "Overleg over de opbouw van het menu, de zoekfunctie en de plek van de contactgegevens op alle pagina's van de site";

/** Every line has a text and a date of its own, so each can be found back on the pages. */
function invoiceWith(count: number, over: Partial<CashflowInvoiceFull> = {}): CashflowInvoiceFull {
  const input = Array.from({ length: count }, (_, index) => ({
    taskDescription: `#${index + 1} ${index % 4 === 1 ? LONG : "Ontwerp"}`,
    type: index % 7 === 3 ? ("travel_costs" as const) : ("hours" as const),
    quantity: 2,
    unitPrice: 80,
    date: Date.UTC(2026, 0, 1) + index * DAY,
  }));
  const totals = lineTotals(input);
  return {
    id: 1,
    invoiceNumber: "2026-099",
    name: null,
    status: "sent",
    dateCreated: Date.UTC(2026, 11, 1),
    dateService: null,
    paymentDueDate: Date.UTC(2026, 11, 15),
    datePaid: null,
    isKor: true,
    vatTotal: 0,
    turnoverBefore: 0,
    createdAt: "",
    mailedAt: null,
    remindedAt: null,
    changedAt: null,
    projectId: null,
    projectName: null,
    projectLocation: null,
    clientId: 1,
    clientName: "Voorbeeldklant",
    clientAddress: "Voorbeeldstraat 1",
    clientEmail: "naam@voorbeeld.test",
    clientKvk: null,
    tradeNameId: 1,
    tradeNameDisplay: "Voorbeeldstudio",
    tradeNameAddress: "Voorbeeldlaan 1",
    tradeNameIban: "NL00 BANK 0000 0000 00",
    tradeNameKvk: null,
    tradeNameVat: null,
    lines: input.map((line, index) => ({
      ...line,
      id: index,
      invoiceId: 1,
      totalCost: totals[index],
      discountType: null,
      discountValue: null,
      vatRate: null,
    })),
    total: sumAmounts(totals),
    ...over,
  };
}

interface Piece {
  text: string;
  top: number;
  size: number;
}

/** The pieces of text on every page, with their distance to the top. */
async function pagesOf(invoice: CashflowInvoiceFull): Promise<Piece[][]> {
  const blob = await buildInvoicePDFBlob(invoice);
  const document = await getDocument({ data: new Uint8Array(await blob.arrayBuffer()), verbosity: 0 }).promise;
  const pages: Piece[][] = [];
  for (let number = 1; number <= document.numPages; number++) {
    const page = await document.getPage(number);
    const { height } = page.getViewport({ scale: 1 });
    const { items } = await page.getTextContent();
    pages.push(
      items.flatMap((item) =>
        "str" in item && item.str.trim() ? [{ text: item.str, top: height - item.transform[5], size: item.height }] : [],
      ),
    );
  }
  return pages;
}

const textOf = (page: Piece[]) => page.map((piece) => piece.text).join(" ");
const longDate = (timestamp: number | null) =>
  new Date(timestamp ?? 0).toLocaleDateString("nl-NL", { day: "numeric", month: "long", year: "numeric", timeZone: "UTC" });

/** The same invoice with btw: mostly the high rate, some lines at 9% and some without. */
function taxed(invoice: CashflowInvoiceFull): CashflowInvoiceFull {
  const lines = invoice.lines.map((line, index) => ({ ...line, vatRate: index % 5 === 4 ? null : index % 3 === 2 ? (9 as const) : (21 as const) }));
  const vat = vatTotal(lines);
  return { ...invoice, isKor: false, lines, vatTotal: vat, total: sumAmounts([invoice.total, vat]), tradeNameVat: "NL000000000B00" };
}

/** What is wrong with the way an invoice is spread over its pages. */
async function faultsOf(invoice: CashflowInvoiceFull, closing = ["kleineondernemersregeling"]): Promise<string[]> {
  const pages = await pagesOf(invoice);
  const faults: string[] = [];
  pages.forEach((page, index) => {
    const text = textOf(page);
    const name = `${invoice.lines.length} lines, page ${index + 1}:`;
    const footer = page.find((piece) => piece.text.includes("Bedankt"));
    if (!footer || Math.abs(footer.top - (pages[0].find((piece) => piece.text.includes("Bedankt"))?.top ?? 0)) > 1) {
      faults.push(`${name} footer not in its place`);
    }
    if (!text.includes("2026-099")) faults.push(`${name} no invoice number`);
    if (!text.includes(`${index + 1} van ${pages.length}`)) faults.push(`${name} no page number`);
    if (!text.includes("OMSCHRIJVING")) faults.push(`${name} no column titles`);
    if (!/#\d+/.test(text)) faults.push(`${name} no lines`);
    const lowest = Math.max(...page.filter((piece) => !footer || piece.top < footer.top - 1).map((piece) => piece.top));
    if (footer && lowest > footer.top - 14) faults.push(`${name} text runs into the footer`);
  });
  invoice.lines.forEach((line, index) => {
    const start = new RegExp(`^#${index + 1}(?!\\d)`);
    const page = pages.find((pieces) => pieces.some((piece) => start.test(piece.text)));
    const from = page?.findIndex((piece) => start.test(piece.text)) ?? -1;
    const at = page?.findIndex((piece, place) => place > from && piece.text.startsWith(longDate(line.date))) ?? -1;
    if (!page || at === -1) return faults.push(`line ${index + 1} is not in one piece on a page`);
    if (page[at].top - page[at - 1].top < page[at].size) faults.push(`the date of line ${index + 1} is over its text`);
  });
  const last = textOf(pages[pages.length - 1]);
  for (const part of ["Totaal te betalen", "Factuurdatum", "Uiterste betaaldatum", ...closing]) if (!last.includes(part)) faults.push(`"${part}" is not on the last page`);
  return faults;
}

describe("the PDF of an invoice", () => {
  it("fits on one page when it is short", async () => {
    expect(await pagesOf(invoiceWith(5))).toHaveLength(1);
  });

  it("keeps lines, totals and column titles together, wherever the pages break", async () => {
    const faults: string[] = [];
    for (const count of [1, 7, 8, 9, 10, 11, 12, 13, 14, 15, 28, 29, 30, 31, 32, 60]) {
      faults.push(...(await faultsOf(invoiceWith(count))));
    }
    expect(faults).toEqual([]);
  }, 30_000);

  it("keeps the btw per rate with the total on the last page", async () => {
    const faults: string[] = [];
    for (const count of [3, 9, 10, 11, 12, 13, 30, 31]) {
      faults.push(...(await faultsOf(taxed(invoiceWith(count)), ["Totaal zonder btw", "21% btw", "9% btw"])));
    }
    expect(faults).toEqual([]);
  }, 30_000);

  it("shows the rate of every line and what the btw comes to, and no btw at all with the KOR", async () => {
    const invoice = taxed(invoiceWith(5));
    const text = textOf((await pagesOf(invoice))[0]).replace(/\s+/g, " ");
    expect(invoice).toMatchObject({ vatTotal: 115.2, total: 915.2 });
    for (const part of ["BTW", "Btw-nummer", "21% btw over € 480,00", "€ 100,80", "9% btw over € 160,00", "€ 14,40", "€ 800,00", "€ 915,20"]) {
      expect(text).toContain(part);
    }
    expect(text).not.toContain("kleineondernemersregeling");
    expect(textOf((await pagesOf(invoiceWith(5)))[0])).not.toMatch(/21%|Totaal zonder/);
  });

  it("does not break Dutch words and keeps the lines of a text together", async () => {
    const [page] = await pagesOf(invoiceWith(1, { tradeNameDisplay: "Voorbeeld Webstudio en Fotografie" }));
    expect(textOf(page)).toContain("Fotografie");
    const note = page.findIndex((piece) => piece.text.includes("kleineondernemersregeling"));
    expect(page[note + 1].top - page[note].top).toBeLessThan(18);
  });

  it("calls travel costs and a discount by their type when nothing was typed", async () => {
    const invoice = invoiceWith(1);
    const [line] = invoice.lines;
    invoice.lines = [
      { ...line, taskDescription: "", type: "travel_costs" },
      { ...line, id: 2, taskDescription: "", type: "discount", discountType: "percentage", discountValue: 10, date: null },
    ];
    const text = textOf((await pagesOf(invoice))[0]);
    expect(text.match(/Reiskosten/g)).toHaveLength(1);
    expect(text).toContain("Korting 10%");
  });

  it("shows all of a description that is longer than a page", async () => {
    const words = Array.from({ length: 1200 }, (_, index) => `woord${index}`);
    const invoice = invoiceWith(2);
    invoice.lines[0].taskDescription = words.join(" ");
    const text = (await pagesOf(invoice)).map(textOf).join(" ");
    expect(words.filter((word) => !text.includes(word))).toEqual([]);
    expect(text).toContain("Totaal te betalen");
  }, 30_000);
});
