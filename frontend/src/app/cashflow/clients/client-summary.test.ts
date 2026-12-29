import { describe, expect, test } from "bun:test";
import type { CashflowClient } from "@/lib/api";
import { clientIncome, clientSince, clientSummary, owedBy, rateText } from "./client-summary";

const client = { totalOpen: 0, totalOverdue: 0, invoiceCount: 0, address: "Marktplein 5" as string | null, email: "a@voorbeeld.example" as string | null };
const plain = (text: string | null) => text?.replace(/\s/g, " ") ?? null;
const summary = (part: Partial<typeof client>) => {
  const { meta, metaTone } = clientSummary({ ...client, ...part });
  return [plain(meta), metaTone];
};

describe("the one fact in the row of a client", () => {
  test("what is late goes before everything else", () => {
    expect(summary({ totalOverdue: 540, totalOpen: 1800, invoiceCount: 18 })).toEqual(["€ 540,00 te laat", "danger"]);
  });
  test("then a missing address, which every invoice needs", () => {
    expect(summary({ totalOverdue: 540, address: null })).toEqual(["€ 540,00 te laat · adres ontbreekt", "danger"]);
    expect(summary({ totalOpen: 1800, address: null })).toEqual(["Adres ontbreekt", "danger"]);
    expect(summary({ address: null, email: null })).toEqual(["Adres en e-mailadres ontbreken", "danger"]);
    expect(summary({ invoiceCount: 3, address: " " })).toEqual(["Adres ontbreekt", "danger"]);
  });
  test("then what is open, then how many invoices there are", () => {
    expect(summary({ totalOpen: 1800, invoiceCount: 18 })).toEqual(["€ 1.800,00 openstaand", "quiet"]);
    expect(summary({ invoiceCount: 18 })).toEqual(["18 facturen", "quiet"]);
    expect(summary({ invoiceCount: 1 })).toEqual(["1 factuur", "quiet"]);
    expect(summary({})).toEqual(["Nog geen facturen", "quiet"]);
  });
  test("what has to be paid back is open too, but never late", () => {
    expect(summary({ totalOpen: -50, invoiceCount: 2 })).toEqual(["€ -50,00 openstaand", "quiet"]);
    expect(summary({ totalOpen: -50, totalOverdue: -50, invoiceCount: 2 })).toEqual(["€ -50,00 openstaand", "quiet"]);
  });
  test("a rest smaller than a cent is not owed", () => {
    expect(summary({ totalOpen: 0.1 + 0.2 - 0.3, totalOverdue: 0.1 + 0.2 - 0.3, invoiceCount: 2 })).toEqual(["2 facturen", "quiet"]);
  });
});

describe("what an opened client still has to pay", () => {
  const owed = (totalOverdue: number, totalOpen: number) => {
    const { late, open } = owedBy({ totalOverdue, totalOpen });
    return [plain(late), plain(open)];
  };
  test("what is open is only said when it is not the same as what is late", () => {
    expect(owed(540, 540)).toEqual(["€ 540,00", null]);
    expect(owed(0.1 + 0.2, 0.3)).toEqual(["€ 0,30", null]);
    expect(owed(540, 1800)).toEqual(["€ 540,00", "€ 1.800,00"]);
    expect(owed(0, 1800)).toEqual([null, "€ 1.800,00"]);
    expect(owed(0, 0)).toEqual([null, null]);
  });
});

test("a rate shows every decimal it has", () => {
  expect(plain(rateText(75))).toBe("€ 75,00 per uur");
  expect(plain(rateText(82.505))).toBe("€ 82,505 per uur");
});

test("a client is one since the first invoice, also when it was added later", () => {
  const stats = (...years: number[]) => ({ years: years.map((year) => ({ year, paid: 1, open: 0, planned: 0 })) }) as CashflowClient["stats"];
  expect(clientSince({ createdAt: "2026-05-01 10:00:00", stats: stats(2024, 2026) })).toBe("2024");
  expect(clientSince({ createdAt: "2026-05-01 10:00:00", stats: stats(2027) })).toBe("2026");
  expect(clientSince({ createdAt: "2026-05-01 10:00:00", stats: stats() })).toBe("2026");
});

describe("what the row of a client has on the right", () => {
  const now = new Date(2026, 11, 20);
  const income = (stats: Partial<CashflowClient["stats"]>) => {
    const { value, note } = clientIncome({ stats: { income: 0, lastInvoiceAt: null, years: [], ...stats } as CashflowClient["stats"] }, now);
    return [plain(value ?? null), note ?? null];
  };
  test("is what came in, with the date of the last invoice", () => {
    expect(income({ income: 500, lastInvoiceAt: new Date(2026, 4, 3, 12).getTime() })).toEqual(["€ 500,00", "laatst 3 mei"]);
    expect(income({ income: 500, lastInvoiceAt: new Date(2024, 4, 3, 12).getTime() })).toEqual(["€ 500,00", "laatst 3 mei 2024"]);
  });
  test("is what is planned while nothing came in", () => {
    expect(income({ years: [{ year: 2027, paid: 0, open: 0, planned: 400 }] })).toEqual(["€ 400,00", "gepland"]);
    expect(income({})).toEqual([null, null]);
  });
});
