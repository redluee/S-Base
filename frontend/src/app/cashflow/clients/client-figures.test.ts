import { describe, expect, it } from "bun:test";
import type { CashflowClient } from "@/lib/api";
import { averageDaysToPay, broughtIn, clientSortOf, shareOf, sortClients } from "./client-figures";

type Stats = CashflowClient["stats"];
const NONE: Stats = { income: 0, chargedCount: 0, paidCount: 0, averageInvoice: null, daysToPay: null, lastInvoiceAt: null, years: [] };
const client = (id: number, name: string, stats: Partial<Stats> = {}, createdAt = "2026-01-01 10:00:00") =>
  ({ id, name, createdAt, invoiceCount: stats.chargedCount ?? 0, stats: { ...NONE, ...stats } }) as CashflowClient;

const small = client(1, "Alfa", { income: 250, chargedCount: 1, paidCount: 1, daysToPay: 30, lastInvoiceAt: Date.UTC(2026, 10, 1) });
const large = client(2, "Bravo", { income: 750, chargedCount: 4, paidCount: 3, daysToPay: 10, lastInvoiceAt: Date.UTC(2026, 2, 1) }, "2026-02-01 10:00:00");
const fresh = client(3, "Charlie", {}, "2026-12-01 10:00:00");
const names = (clients: CashflowClient[]) => clients.map(({ name }) => name).join(" ");

describe("the figures of clients", () => {
  it("gives the part of all income in whole percents, and nothing for who paid nothing", () => {
    expect(shareOf(large, [small, large, fresh])).toBe(75);
    expect(shareOf(fresh, [small, large, fresh])).toBeNull();
    expect(shareOf(fresh, [fresh])).toBeNull();
  });

  it("counts every paid invoice once in the average number of days", () => {
    expect(averageDaysToPay([small, large, fresh])).toBe(15);
    expect(averageDaysToPay([fresh])).toBeNull();
  });

  it("puts who paid the most in a year first, and shows what is planned for a year without payments", () => {
    const less = client(4, "Delta", { years: [{ year: 2026, paid: 40, open: 5, planned: 6 }, { year: 2027, paid: 0, open: 0, planned: 90 }] });
    const more = client(5, "Echo", { years: [{ year: 2026, paid: 60, open: 0, planned: 0 }, { year: 2027, paid: 0, open: 0, planned: 10 }] });
    const amounts = (year: number) => {
      const { isPlanned, amounts } = broughtIn([less, more, fresh], year);
      return [isPlanned, ...amounts.map(({ client: { name }, amount }) => `${name} ${amount}`)];
    };
    expect(amounts(2026)).toEqual([false, "Echo 60", "Delta 40"]);
    expect(amounts(2027)).toEqual([true, "Delta 90", "Echo 10"]);
    expect(amounts(2025)).toEqual([true]);
  });
});

describe("sortClients", () => {
  const all = [fresh, small, large];
  it("has an order for each choice", () => {
    expect(names(sortClients(all, "income"))).toBe("Bravo Alfa Charlie");
    expect(names(sortClients(all, "lastInvoice"))).toBe("Alfa Bravo Charlie");
    expect(names(sortClients(all, "added"))).toBe("Charlie Bravo Alfa");
    expect(names(sortClients(all, "name"))).toBe("Alfa Bravo Charlie");
  });

  it("starts with who matters most, also after an address with an order that does not exist", () => {
    expect(clientSortOf("no such order")).toBe("relevance");
    expect(sortClients(all, "relevance")[0].name).toBe("Bravo");
  });
});
