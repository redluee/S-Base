import { describe, expect, it } from "bun:test";
import { byRelevance, type RankedClient } from "./cashflow-clients";

const NOW = Date.parse("2026-12-01T12:00:00Z");

function client(name: string, part: Partial<RankedClient & RankedClient["stats"]> = {}): RankedClient {
  const { income = 0, lastInvoiceAt = null, invoiceCount = 0, createdAt = "2024-01-01 09:00:00" } = part;
  return { name, createdAt, invoiceCount, stats: { income, lastInvoiceAt } };
}
const order = (clients: RankedClient[]) => byRelevance(clients, NOW).map(({ name }) => name);

describe("byRelevance", () => {
  it("puts the client with the most invoices first when the rest is equal", () => {
    expect(order([client("Weinig", { invoiceCount: 1 }), client("Veel", { invoiceCount: 8 })])).toEqual([
      "Veel",
      "Weinig",
    ]);
  });

  it("looks at the income between clients with as many invoices", () => {
    const equal = { invoiceCount: 4, lastInvoiceAt: NOW };
    expect(order([client("Klein", { ...equal, income: 200 }), client("Groot", { ...equal, income: 9000 })])).toEqual([
      "Groot",
      "Klein",
    ]);
  });

  it("puts who was charged lately above who was charged as much long ago", () => {
    const equal = { invoiceCount: 4, income: 500 };
    const old = client("Oud", { ...equal, lastInvoiceAt: Date.parse("2022-03-01T12:00:00Z") });
    expect(order([old, client("Kort", { ...equal, lastInvoiceAt: Date.parse("2026-11-01T12:00:00Z") })])).toEqual([
      "Kort",
      "Oud",
    ]);
  });

  it("puts a client that was just added above one that was added long ago without invoices", () => {
    expect(order([client("Aap"), client("Nieuw", { createdAt: "2026-11-30 09:00:00" })])).toEqual(["Nieuw", "Aap"]);
  });

  it("goes by name when nothing else differs and leaves the given list as it is", () => {
    const clients = [client("Zeef"), client("Aap")];
    expect(order(clients)).toEqual(["Aap", "Zeef"]);
    expect(clients.map(({ name }) => name)).toEqual(["Zeef", "Aap"]);
  });

  it("does not let a client that got more back than it paid pull the order apart", () => {
    expect(order([client("Terug", { invoiceCount: 1, income: -500 }), client("Leeg")])).toEqual(["Terug", "Leeg"]);
  });
});
