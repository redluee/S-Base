import { beforeAll, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { cashflowClients, financeGoals, financeImportSources, financeTransactions, users } from "../../db/schema";
import type { FinanceSubscriptions } from "../../types/finance";
import { csv, useTransactionsFixture } from "./transactions-test-fixture";

const { service, ids, selections, initial, http } = useTransactionsFixture("finance-transaction-http");
let owner: number, other: number, forbidden: number;
beforeAll(() => {
  ({ owner, other, forbidden } = ids);
});

describe("Finance reset and HTTP isolation", () => {
  it("requires explicit confirmation and removes only the owner's finance data", () => {
    initial();
    initial(other);
    db.insert(financeGoals).values({ userId: owner, name: "Sample legacy goal", targetCents: 10000 }).run();
    const client = db.insert(cashflowClients).values({ userId: owner, name: "Sample business" }).returning().get();
    const foreignBefore = service.accounts.data(other);
    const userBefore = db.select().from(users).where(eq(users.userId, owner)).get();
    expect(() => service.transactions.resetFinance(owner, {})).toThrow("finance.settings.confirmRequired");
    expect(service.accounts.data(owner).accounts).toHaveLength(2);
    service.transactions.resetFinance(owner, { confirmation: "DELETE_FINANCE" });
    expect(service.accounts.data(owner)).toMatchObject({ accounts: [], observations: [] });
    expect(db.select().from(financeGoals).where(eq(financeGoals.userId, owner)).all()).toHaveLength(0);
    expect(service.transactions.transactionList(owner, {}).total).toBe(0);
    expect(db.select().from(financeImportSources).where(eq(financeImportSources.userId, owner)).all()).toHaveLength(0);
    expect(service.accounts.data(other)).toEqual(foreignBefore);
    expect(db.select().from(cashflowClients).where(eq(cashflowClients.id, client.id)).get()).toEqual(client);
    expect(service.transactions.transactionList(other, {}).total).toBe(4);
    expect(db.select().from(users).where(eq(users.userId, owner)).get()).toEqual(userBefore);
    expect(initial().transactionsInserted).toBe(4);
  });
  it("allows imports and reads while rejecting manual transaction edits", async () => {
    expect(service.accounts.data(owner).accounts).toHaveLength(0);
    expect((await http(owner, "/import/preview", "POST", { content: csv, order: "ascending" })).status).toBe(200);
    expect(service.accounts.data(owner).accounts).toHaveLength(0);
    expect(
      (await http(owner, "/import", "POST", { content: csv, order: "ascending", selections: selections() })).status,
    ).toBe(200);
    initial(other);
    const foreignId = service.transactions.transactionList(other, {}).entries[0].id;
    for (const [path, method, body] of [
      ["/transactions", "GET", undefined],
      ["/subscriptions", "GET", undefined],
    ] as const) {
      expect((await http(null, path, method, body)).status).toBe(401);
      expect((await http(forbidden, path, method, body)).status).toBe(403);
    }
    expect((await http(owner, `/transactions/${foreignId}/transfer`, "PUT", { internalTransfer: true })).status).toBe(
      404,
    );
    const before = service.transactions.transactionList(owner, {});
    const ownId = before.entries[0].id;
    expect((await http(owner, `/transactions/${ownId}/transfer`, "PUT", { internalTransfer: true })).status).toBe(404);
    expect(service.transactions.transactionList(owner, {})).toEqual(before);
    const list = await http(owner, "/transactions");
    expect(list.headers.get("Cache-Control")).toBe("no-store");
    expect(((await list.json()) as { total: number }).total).toBe(4);
  });
  it("scopes subscription spending to the authenticated user's accounts", async () => {
    initial();
    initial(other);
    const account = service.accounts.data(owner).accounts[0];
    const foreign = service.accounts.data(other).accounts[0];
    for (const [accountId, amountCents] of [
      [account.id, -1200],
      [foreign.id, -9900],
    ]) {
      for (const date of ["2025-01-01", "2025-02-01", "2025-03-01"]) {
        db.insert(financeTransactions)
          .values({
            accountId,
            fingerprint: `subscription-${accountId}-${date}`,
            date,
            amountCents,
            name: "Sample subscription",
            description: "",
          })
          .run();
      }
    }
    const response = await http(owner, "/subscriptions");
    expect(response.status).toBe(200);
    expect(response.headers.get("Cache-Control")).toBe("no-store");
    const report = (await response.json()) as FinanceSubscriptions;
    expect(report.totalCents).toBe(3600);
    expect(report.entries).toHaveLength(1);
    expect(report.entries[0].accountId).toBe(account.id);
    expect(service.subscriptions.list(other).totalCents).toBe(29700);
  });
  it("automatically recognizes subscriptions from imports without manual setup or duplicate spending", async () => {
    const content = [
      "Datum;Naam / Omschrijving;Rekening;Tegenrekening;Af Bij;Bedrag (EUR);Mededelingen;Saldo na mutatie",
      "20250101;Sample subscription;DEMO0001;EXTERNAL0001;Af;12,00;Sample payment;88,00",
      "20250201;Sample subscription;DEMO0001;EXTERNAL0001;Af;12,00;Sample payment;76,00",
      "20250301;Sample subscription;DEMO0001;EXTERNAL0001;Af;15,00;Sample payment;61,00",
    ].join("\n");
    const source = service.imports.previewImport(owner, { content, order: "ascending" }).sources[0];
    const body = {
      content,
      order: "ascending",
      selections: [
        {
          sourceKey: source.sourceKey,
          newAccount: { name: "Sample current", type: "current" },
          extendOpening: false,
          entries: source.balances.map((entry) => ({ date: entry.date, expectedCents: null })),
        },
      ],
    };
    expect((await http(owner, "/import", "POST", body)).status).toBe(200);
    const report = (await (await http(owner, "/subscriptions")).json()) as FinanceSubscriptions;
    expect(report.entries).toHaveLength(1);
    expect(report.entries[0]).toMatchObject({
      name: "Sample subscription",
      cadence: "monthly",
      monthlyCents: 1500,
      totalCents: 3900,
      paymentCount: 3,
    });
    const matched = service.imports.previewImport(owner, { content, order: "ascending" }).sources[0];
    const accountId = matched.matchedAccountId!;
    const observations = service.accounts.history(owner, accountId);
    service.imports.importBalances(owner, {
      content,
      order: "ascending",
      selections: [
        {
          sourceKey: matched.sourceKey,
          accountId,
          extendOpening: false,
          entries: matched.balances.map((entry) => ({
            date: entry.date,
            expectedCents: observations.find((observation) => observation.date === entry.date)?.balanceCents ?? null,
          })),
        },
      ],
    });
    expect(service.subscriptions.list(owner)).toEqual(report);
  });
  it("authenticates resets, requires confirmation and isolates deletion to the session owner", async () => {
    initial();
    initial(other);
    const before = service.accounts.data(owner);
    const foreignBefore = service.accounts.data(other);
    const confirmation = { confirmation: "DELETE_FINANCE", userId: other };
    expect((await http(null, "/settings/reset", "POST", confirmation)).status).toBe(401);
    expect((await http(forbidden, "/settings/reset", "POST", confirmation)).status).toBe(403);
    for (const body of [{}, { confirmation: "" }, { confirmation: "VERWIJDEREN" }]) {
      expect((await http(owner, "/settings/reset", "POST", body)).status).toBe(400);
      expect(service.accounts.data(owner)).toEqual(before);
    }
    const response = await http(owner, "/settings/reset", "POST", confirmation);
    expect(response.status).toBe(200);
    expect(response.headers.get("Cache-Control")).toBe("no-store");
    expect(await response.json()).toEqual({ success: true });
    expect(service.accounts.data(owner)).toMatchObject({ accounts: [], observations: [] });
    expect(service.transactions.transactionList(owner, {}).total).toBe(0);
    expect(service.accounts.data(other)).toEqual(foreignBefore);
    expect(service.transactions.transactionList(other, {}).total).toBe(4);
    expect((await http(owner, "/settings/reset", "POST", confirmation)).status).toBe(200);
    expect(initial().transactionsInserted).toBe(4);
  });
});

describe("Finance transaction list", () => {
  it("pages with a custom page size and links internal transfers to the other account", async () => {
    initial();
    const all = service.transactions.transactionList(owner, { pageSize: "1000" });
    expect(all).toMatchObject({ total: 4, page: 1, pageSize: 1000 });
    expect(all.entries).toHaveLength(4);
    const ids = new Map(service.accounts.data(owner).accounts.map((account) => [account.name, account.id]));
    const outgoing = all.entries.find((entry) => entry.name === "Sample savings")!;
    const incoming = all.entries.find((entry) => entry.name === "Sample current")!;
    expect(outgoing).toMatchObject({ internalTransfer: true, counterpartyAccountId: ids.get("Sample account 1") });
    expect(incoming).toMatchObject({ internalTransfer: true, counterpartyAccountId: ids.get("Sample account 0") });
    expect(all.entries.find((entry) => entry.name === "Sample shop")).not.toHaveProperty("counterpartyAccountId");
    const second = service.transactions.transactionList(owner, { pageSize: "3", page: "2" });
    expect(second).toMatchObject({ total: 4, page: 2, pageSize: 3 });
    expect(second.entries.map((entry) => entry.id)).toEqual([all.entries[3].id]);
    expect(service.transactions.transactionList(owner, {}).pageSize).toBe(50);
    for (const pageSize of ["0", "1001", "2.5", "many"])
      expect((await http(owner, `/transactions?pageSize=${pageSize}`)).status).toBe(400);
    expect((await http(owner, "/transactions?pageSize=1000")).status).toBe(200);
  });

  it("returns the same entries page by page as in one page, with and without filters", () => {
    initial();
    const account = service.accounts.data(owner).accounts.find((entry) => entry.type === "current")!;
    for (let index = 0; index < 11; index++)
      db.insert(financeTransactions)
        .values({
          accountId: account.id,
          date: `2025-01-0${(index % 3) + 1}`,
          amountCents: index % 4 ? -100 - index : 100 + index,
          name: index % 5 ? `Sample Ünit ${index}` : " ",
          description: index % 2 ? "Sample card payment" : "",
          fingerprint: `paging-${index}`,
        })
        .run();
    for (const filter of [{}, { search: " ünit " }, { search: "CARD" }, { subscriptionCandidate: "true" }]) {
      const all = service.transactions.transactionList(owner, { ...filter, pageSize: "1000" });
      const pages = [1, 2, 3, 4, 5, 6].map((page) =>
        service.transactions.transactionList(owner, { ...filter, pageSize: "3", page: String(page) }),
      );
      expect(pages.flatMap((page) => page.entries)).toEqual(all.entries);
      for (const page of pages) expect(page.total).toBe(all.entries.length);
    }
    const candidates = service.transactions.transactionList(owner, { subscriptionCandidate: "true" }).entries;
    expect(candidates.length).toBeGreaterThan(0);
    for (const entry of candidates) {
      expect(entry.amountCents).toBeLessThan(0);
      expect(entry.internalTransfer).toBe(false);
      expect(entry.name.trim()).not.toBe("");
    }
    expect(service.transactions.transactionList(owner, { search: "ünit" }).total).toBe(8);
    expect(service.transactions.transactionList(owner, { start: "2025-01-02", end: "2025-01-02" }).entries).toEqual(
      service.transactions
        .transactionList(owner, { pageSize: "1000" })
        .entries.filter((entry) => entry.date === "2025-01-02"),
    );
  });

  it("rejects custom periods shorter than a week for transactions and breakdowns", async () => {
    initial();
    const short = { start: "2025-01-01", end: "2025-01-06", period: "custom" };
    expect(() => service.transactions.transactionList(owner, short)).toThrow("finance.customPeriodTooShort");
    expect(() => service.breakdowns.breakdown(owner, { ...short, direction: "spending" })).toThrow(
      "finance.customPeriodTooShort",
    );
    const week = { ...short, end: "2025-01-07" };
    expect(service.transactions.transactionList(owner, week).total).toBe(4);
    expect(service.breakdowns.breakdown(owner, { ...week, direction: "spending" }).transactionCount).toBe(1);
    for (const period of [undefined, "month", "year", "all"])
      expect(service.transactions.transactionList(owner, { ...short, period }).total).toBe(4);
    expect(() => service.transactions.transactionList(owner, { ...short, period: "day" })).toThrow(
      "finance.invalidPeriod",
    );
    const response = await http(owner, "/transactions?start=2025-01-01&end=2025-01-06&period=custom");
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ minDays: 7, error: "finance.customPeriodTooShort" });
    const breakdown = await http(owner, "/breakdown?direction=income&start=2025-01-01&end=2025-01-06&period=custom");
    expect(breakdown.status).toBe(400);
    expect(
      (await http(owner, "/breakdown?direction=income&start=2025-01-01&end=2025-01-07&period=custom")).status,
    ).toBe(200);
  });
});
