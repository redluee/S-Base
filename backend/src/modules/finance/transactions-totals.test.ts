import { beforeAll, describe, expect, it } from "bun:test";
import type { FinanceDashboard } from "../../types/finance";
import { FinanceService } from "./index";
import { csv, overrideTransfer, useTransactionsFixture } from "./transactions-test-fixture";

const { service, ids, initial, http } = useTransactionsFixture("finance-totals");
let owner: number, other: number, forbidden: number;
beforeAll(() => {
  ({ owner, other, forbidden } = ids);
});

describe("Finance transaction imports and totals", () => {
  it("protects budget spending details and filters them to the signed-in user", async () => {
    initial();
    expect((await http(null, "/budget/transactions?date=2025-01-03")).status).toBe(401);
    expect((await http(forbidden, "/budget/transactions?date=2025-01-03")).status).toBe(403);
    expect((await http(owner, "/budget/transactions?date=invalid")).status).toBe(400);
    expect((await http(owner, "/budget/transactions?date=2025-01-03&page=0")).status).toBe(400);
    const response = await http(owner, "/budget/transactions?date=2025-01-03");
    expect(response.status).toBe(200);
    expect(
      ((await response.json()) as { entries: { amountCents: number }[] }).entries.map((entry) => entry.amountCents),
    ).toEqual([-1000]);
    expect(
      ((await (await http(other, "/budget/transactions?date=2025-01-03")).json()) as { total: number }).total,
    ).toBe(0);
  });
  it("includes the missing side of untracked savings transfers without changing recorded balances", async () => {
    const content = [
      "Datum;Rekening;Tegenrekening;Af Bij;Bedrag (EUR);Mededelingen;Saldo na mutatie",
      "20250101;DEMO0001;EXTERNAL0001;Bij;100,00;Sample salary;100,00",
      "20250102;DEMO0001;;Bij;20,00;Van Oranje spaarrekening S00000001;120,00",
      "20250103;DEMO0001;EXTERNAL0001;Bij;50,00;Sample salary;170,00",
      "20250104;DEMO0001;;Af;10,00;Naar Oranje spaarrekening S00000001;160,00",
      "20250105;DEMO0001;EXTERNAL0002;Af;5,00;Sample shop;155,00",
      "20250106;DEMO0001;EXTERNAL0001;Bij;0,50;Sample interest;155,50",
    ].join("\n");
    const entries = service.imports
      .previewImport(owner, { content, order: "ascending" })
      .sources[0].balances.map((entry) => ({ date: entry.date, expectedCents: null }));
    service.imports.importBalances(owner, {
      content,
      order: "ascending",
      selections: [
        { sourceKey: "1", newAccount: { name: "Sample current", type: "current" }, extendOpening: false, entries },
      ],
    });
    const before = service.accounts.data(owner);
    const report = (await (await http(owner, "/dashboard?period=all&date=2025-01-06")).json()) as FinanceDashboard;
    expect(report.history.every((point: object) => !("transferAdjustedTotalCents" in point))).toBe(true);
    expect(report.history.map((point) => point.totalCents)).toEqual([12000, 12000, 17000, 17000, 16500, 16550]);
    expect(report.end.totalCents).toBe(16550);
    expect(report.end.accounts.find((account: { inferred?: boolean }) => account.inferred)).toMatchObject({
      balanceCents: 1000,
      inferred: true,
    });
    expect(report.activity).toMatchObject({ incomeCents: 15050, spendingCents: 500, excludedCount: 2 });
    expect(service.accounts.data(owner)).toEqual(before);
    expect(
      service.budget.dashboard(other, "all", "2025-01-06").history.every((point) => point.totalCents === null),
    ).toBe(true);
    const past = service.budget.dashboard(owner, "all", "2025-01-02");
    expect(past.history.map((point) => point.totalCents)).toEqual([12000, 12000]);
    const incoming = service.transactions
      .transactionList(owner, {})
      .entries.find((entry) => entry.date === "2025-01-02")!;
    overrideTransfer(incoming.id, false);
    const corrected = service.budget.dashboard(owner, "all", "2025-01-06");
    expect(corrected.history[1].totalCents! - corrected.history[0].totalCents!).toBe(2000);
    expect(corrected.history[3].totalCents).toBe(corrected.history[2].totalCents);
    expect(corrected.activity.incomeCents).toBe(report.activity!.incomeCents + 2000);
    overrideTransfer(incoming.id, null);
    expect(service.budget.dashboard(owner, "all", "2025-01-06").history).toEqual(report.history);
  });
  it("keeps historical chart values identical across all, year and month filters", () => {
    const content = [
      "Datum;Rekening;Tegenrekening;Af Bij;Bedrag (EUR);Mededelingen;Saldo na mutatie",
      "20240101;DEMO0001;EXTERNAL0001;Bij;100,00;Sample salary;100,00",
      "20240210;DEMO0001;;Bij;20,00;Van Oranje spaarrekening S00000001;120,00",
      "20240211;DEMO0001;EXTERNAL0001;Bij;50,00;Sample salary;170,00",
      "20250102;DEMO0001;;Bij;30,00;Van Oranje spaarrekening S00000001;200,00",
      "20250201;DEMO0001;;Af;10,00;Naar Oranje spaarrekening S00000001;190,00",
    ].join("\n");
    const entries = service.imports
      .previewImport(owner, { content, order: "ascending" })
      .sources[0].balances.map((entry) => ({ date: entry.date, expectedCents: null }));
    service.imports.importBalances(owner, {
      content,
      order: "ascending",
      selections: [
        { sourceKey: "1", newAccount: { name: "Sample current", type: "current" }, extendOpening: false, entries },
      ],
    });
    const all = service.budget.dashboard(owner, "all", "2025-02-01");
    expect(all.history.find((point) => point.date === "2024-02-10")?.totalCents).toBe(15000);
    for (const [period, end] of [
      ["year", "2024-12-31"],
      ["month", "2024-02-29"],
      ["month", "2024-01-31"],
      ["all", "2024-02-10"],
    ] as const) {
      const filtered = service.budget.dashboard(owner, period, end);
      expect(filtered.history.length).toBeGreaterThan(0);
      for (const point of filtered.history) {
        expect(point.totalCents).toBe(point.accounts.reduce((sum, account) => sum + account.balanceCents!, 0));
        const matching = all.history.find((entry) => entry.date === point.date);
        if (matching) {
          expect(point.totalCents).toBe(matching.totalCents);
        }
      }
    }
  });
  it("honors an explicit own-transfer flag even when the other account has never been imported", async () => {
    const content = [
      "Datum;Rekening;Tegenrekening;Af Bij;Bedrag (EUR);Mededelingen;Saldo na mutatie",
      "20250101;DEMO0001;EXTERNAL0001;Bij;100,00;Sample salary;100,00",
      "20250102;DEMO0001;CLOSED0001;Bij;40,00;Sample payout;140,00",
    ].join("\n");
    const entries = service.imports
      .previewImport(owner, { content, order: "ascending" })
      .sources[0].balances.map((entry) => ({ date: entry.date, expectedCents: null }));
    service.imports.importBalances(owner, {
      content,
      order: "ascending",
      selections: [
        { sourceKey: "1", newAccount: { name: "Sample payment", type: "current" }, extendOpening: false, entries },
      ],
    });
    const payout = service.transactions
      .transactionList(owner, {})
      .entries.find((entry) => entry.date === "2025-01-02")!;
    expect(payout.internalTransfer).toBe(false);
    const before = service.accounts.data(owner);
    overrideTransfer(payout.id, true);
    const report = service.budget.dashboard(owner, "all", "2025-01-02");
    expect(report.history.map((point) => point.totalCents)).toEqual([14000, 14000]);
    expect(report.end.accounts.find((account) => account.inferred)).toMatchObject({
      type: "untracked",
      balanceCents: 0,
    });
    expect(report.activity).toMatchObject({ incomeCents: 10000, excludedCount: 1 });
    expect(service.accounts.data(owner)).toEqual(before);
    expect(service.budget.dashboard(other, "all", "2025-01-02").end.accounts).toHaveLength(0);
    overrideTransfer(payout.id, false);
    expect(service.budget.dashboard(owner, "all", "2025-01-02").history.map((point) => point.totalCents)).toEqual([
      10000, 14000,
    ]);
  });
  it("projects known counteraccounts and respects transfer overrides", () => {
    const content = csv + "\n20250104;Sample transfer;DEMO0001;DEMO0002;Af;10,00;Sample transfer;60,00";
    const selected = service.imports
      .previewImport(owner, { content, order: "ascending" })
      .sources.map((source, index) => ({
        sourceKey: source.sourceKey,
        newAccount: { name: `Sample account ${index}`, type: index ? "savings" : "current" },
        extendOpening: false,
        entries: source.balances.map((entry) => ({ date: entry.date, expectedCents: null })),
      }));
    service.imports.importBalances(owner, { content, order: "ascending", selections: selected });
    expect(service.budget.dashboard(owner, "all", "2025-01-04").end.totalCents).toBe(59000);
    expect(
      service.budget
        .dashboard(owner, "all", "2025-01-04")
        .history.every((point) => !("transferAdjustedTotalCents" in point)),
    ).toBe(true);
    const entry = service.transactions.transactionList(owner, {}).entries.find((entry) => entry.date === "2025-01-04")!;
    overrideTransfer(entry.id, false);
    expect(service.budget.dashboard(owner, "all", "2025-01-04").end.totalCents).toBe(58000);
    overrideTransfer(entry.id, null);
    expect(service.budget.dashboard(owner, "all", "2025-01-04").end.totalCents).toBe(59000);
  });
  it("keeps total wealth stable for savings transfers while the savings export is stale", () => {
    const savingsCsv = [
      "Date;Description;Account;Account name;Counterparty;Debit/credit;Amount;Currency;Transaction type;Notifications;Resulting balance",
      "2025-01-01;Sample opening;S000-00001;Sample savings;;Credit;500,00;EUR;Interest;;500,00",
    ].join("\n");
    service.imports.importBalances(owner, {
      content: savingsCsv,
      order: "ascending",
      selections: [
        {
          sourceKey: "1",
          newAccount: { name: "Sample savings", type: "savings" },
          extendOpening: false,
          entries: [{ date: "2025-01-01", expectedCents: null }],
        },
      ],
    });
    const currentCsv = [
      "Datum;Rekening;Tegenrekening;Af Bij;Bedrag (EUR);Mededelingen;Saldo na mutatie",
      "20250101;DEMO0001;EXTERNAL0001;Bij;100,00;Sample salary;100,00",
      "20250102;DEMO0001;;Bij;20,00;Van Oranje spaarrekening S00000001;120,00",
      "20250103;DEMO0001;;Af;10,00;Naar Oranje spaarrekening S00000001;110,00",
      "20250104;DEMO0001;EXTERNAL0002;Af;5,00;Sample shop;105,00",
    ].join("\n");
    const entries = service.imports
      .previewImport(owner, { content: currentCsv, order: "ascending" })
      .sources[0].balances.map((entry) => ({ date: entry.date, expectedCents: null }));
    service.imports.importBalances(owner, {
      content: currentCsv,
      order: "ascending",
      selections: [
        { sourceKey: "1", newAccount: { name: "Sample current", type: "current" }, extendOpening: false, entries },
      ],
    });
    const before = service.accounts.data(owner);
    const report = service.budget.dashboard(owner, "all", "2025-01-04");
    expect(report.history.map((point) => point.totalCents)).toEqual([60000, 60000, 60000, 59500]);
    expect(report.history.map((point) => point.savingsCents)).toEqual([50000, 48000, 49000, 49000]);
    expect(report.comparison.changeCents).toBe(-500);
    expect(service.budget.dashboard(owner, "month", "2025-02-01").start.totalCents).toBe(59500);
    expect(service.accounts.data(owner)).toEqual(before);
    expect(service.budget.dashboard(other, "all", "2025-01-04").end.totalCents).toBeNull();

    const savingsAccount = before.accounts.find((entry) => entry.type === "savings")!;
    const updatedCsv =
      savingsCsv.split("\n")[0] +
      "\n" +
      [
        "2025-01-02;Sample withdrawal;S000-00001;Sample savings;DEMO0001;Debit;20,00;EUR;Withdrawal;;480,00",
        "2025-01-03;Sample deposit;S000-00001;Sample savings;DEMO0001;Credit;10,00;EUR;Deposit;;490,00",
        "2025-01-04;Sample interest;S000-00001;Sample savings;;Credit;0,50;EUR;Interest;;490,50",
      ].join("\n");
    service.imports.importBalances(owner, {
      content: updatedCsv,
      order: "ascending",
      selections: [
        {
          sourceKey: "1",
          accountId: savingsAccount.id,
          extendOpening: false,
          entries: ["02", "03", "04"].map((day) => ({ date: `2025-01-${day}`, expectedCents: null })),
        },
      ],
    });
    expect(service.budget.dashboard(owner, "all", "2025-01-04").history.map((point) => point.totalCents)).toEqual([
      60000, 60000, 60000, 59550,
    ]);
  });
  it("persists a per-user monthly budget and rejects invalid amounts", () => {
    expect(service.accounts.data(owner).monthlyBudgetCents).toBeNull();
    for (const value of [-1, 1.5, "100", undefined, Infinity, 1_000_000_000_001]) {
      expect(() => service.budget.setMonthlyBudget(owner, { monthlyBudgetCents: value })).toThrow();
    }
    service.budget.setMonthlyBudget(owner, { monthlyBudgetCents: 12345 });
    expect(new FinanceService().accounts.data(owner).monthlyBudgetCents).toBe(12345);
    expect(service.accounts.data(other).monthlyBudgetCents).toBeNull();
    service.budget.setMonthlyBudget(owner, { monthlyBudgetCents: null });
    expect(service.budget.dashboard(owner, "month", "2025-01-03").budget).toBeNull();
  });
  it("subtracts only that month's external expenses and handles positive, zero and negative remaining budgets", () => {
    initial();
    service.budget.setMonthlyBudget(owner, { monthlyBudgetCents: 2000 });
    for (const period of ["month", "year", "all"]) {
      expect(service.budget.dashboard(owner, period, "2025-01-03").budget).toEqual({
        month: "2025-01",
        limitCents: 2000,
        spendingCents: 1000,
        remainingCents: 1000,
      });
      expect(service.budget.dashboard(owner, period, "2025-02-01").budget).toEqual({
        month: "2025-02",
        limitCents: 2000,
        spendingCents: 0,
        remainingCents: 2000,
      });
    }
    expect(service.budget.dashboard(owner, "month", "2025-01-02").budget?.remainingCents).toBe(2000);
    service.budget.setMonthlyBudget(owner, { monthlyBudgetCents: 1000 });
    expect(service.budget.dashboard(owner, "month", "2025-01-03").budget?.remainingCents).toBe(0);
    service.budget.setMonthlyBudget(owner, { monthlyBudgetCents: 0 });
    expect(service.budget.dashboard(owner, "month", "2025-01-03").budget?.remainingCents).toBe(-1000);
    const shop = service.transactions.transactionList(owner, {}).entries.find((entry) => entry.name === "Sample shop")!;
    overrideTransfer(shop.id, true);
    expect(service.budget.dashboard(owner, "month", "2025-01-03").budget?.remainingCents).toBe(0);
  });
  it("protects budget settings with authentication and module access and clears only the owner's budget on reset", async () => {
    expect((await http(null, "/settings/budget", "PUT", { monthlyBudgetCents: 100 })).status).toBe(401);
    expect((await http(forbidden, "/settings/budget", "PUT", { monthlyBudgetCents: 100 })).status).toBe(403);
    expect((await http(owner, "/settings/budget", "PUT", { monthlyBudgetCents: -1 })).status).toBe(400);
    expect((await http(owner, "/settings/budget", "PUT", { monthlyBudgetCents: 100 })).status).toBe(200);
    expect(((await (await http(owner, "/")).json()) as { monthlyBudgetCents: number }).monthlyBudgetCents).toBe(100);
    service.budget.setMonthlyBudget(other, { monthlyBudgetCents: 200 });
    service.transactions.resetFinance(owner, { confirmation: "DELETE_FINANCE" });
    expect(service.accounts.data(owner).monthlyBudgetCents).toBeNull();
    expect(service.accounts.data(other).monthlyBudgetCents).toBe(200);
  });
});
