import { beforeAll, describe, expect, it } from "bun:test";
import db from "../../db/client";
import { financeTransactions } from "../../db/schema";
import type { FinanceImportSelection } from "../../types/finance";
import { accountNumberKey } from "./transactions";
import { csv, overrideTransfer, useTransactionsFixture } from "./transactions-test-fixture";
import { savingsTransferAccount } from "./transfer-detection";

const { service, ids, selections, initial } = useTransactionsFixture("finance-transaction-import");
let owner: number, other: number;
beforeAll(() => {
  ({ owner, other } = ids);
});

describe("Finance transaction imports and totals", () => {
  it("stores full transactions, separates transfers, and respects date boundaries", () => {
    expect(initial().transactionsInserted).toBe(4);
    const report = service.budget.dashboard(owner, "all", "2025-01-03");
    expect(report.end.totalCents).toBe(59000);
    expect(report.activity).toMatchObject({
      incomeCents: 10000,
      spendingCents: 1000,
      netCents: 9000,
      transactionCount: 4,
      excludedCount: 2,
    });
    expect(service.transactions.activity(owner, "2025-01-03", "2025-01-03")).toMatchObject({
      incomeCents: 0,
      spendingCents: 1000,
      transactionCount: 1,
    });
    expect(
      service.transactions.transactionList(owner, {}).entries.find((entry) => entry.name === "Sample shop")
        ?.description,
    ).toBe("Sample purchase");
    expect(report.activity?.coverage).toHaveLength(2);
    const current = service.accounts.data(owner).accounts.find((account) => account.type === "current")!;
    expect(report.activity?.accounts).toEqual([{ accountId: current.id, incomeCents: 10000, spendingCents: 1000 }]);
    expect(service.transactions.activity(owner, "2025-01-03", "2025-01-03").accounts).toEqual([
      { accountId: current.id, incomeCents: 0, spendingCents: 1000 },
    ]);
    expect(service.transactions.activity(other, "2025-01-01", "2025-01-03").transactionCount).toBe(0);
  });
  it("excludes Dutch savings transfers with blank counterparties before the savings export is imported", () => {
    const content = [
      "Datum;Rekening;Tegenrekening;Af Bij;Bedrag (EUR);Mededelingen;Saldo na mutatie",
      "20250101;DEMO0001;EXTERNAL0001;Bij;100,00;Sample salary;100,00",
      "20250102;DEMO0001;;Af;20,00;Naar Oranje spaarrekening S00000001 Valutadatum: 02-01-2025;80,00",
      "20250103;DEMO0001;;Bij;10,00;Van Oranje spaarrekening S00000001 Valutadatum: 03-01-2025;90,00",
    ].join("\n");
    const preview = service.imports.previewImport(owner, { content, order: "ascending" });
    service.imports.importBalances(owner, {
      content,
      order: "ascending",
      selections: [
        {
          sourceKey: "1",
          newAccount: { name: "Sample current", type: "current" },
          extendOpening: false,
          entries: preview.sources[0].balances.map((entry) => ({ date: entry.date, expectedCents: null })),
        },
      ],
    });
    expect(service.transactions.activity(owner, "2025-01-01", "2025-01-03")).toMatchObject({
      incomeCents: 10000,
      spendingCents: 0,
      excludedCount: 2,
    });
    expect(service.transactions.activity(owner, "2025-01-02", "2025-01-02")).toMatchObject({
      incomeCents: 0,
      spendingCents: 0,
      excludedCount: 1,
    });
    const savings = [
      "Date;Description;Account;Account name;Counterparty;Debit/credit;Amount;Currency;Transaction type;Notifications;Resulting balance",
      "2025-01-02;Sample deposit;S000-00001;Sample savings;DEMO0001;Credit;20,00;EUR;Deposit;;20,00",
      "2025-01-03;Sample withdrawal;S000-00001;Sample savings;DEMO0001;Debit;10,00;EUR;Withdrawal;;10,00",
      "2025-01-04;Sample interest;S000-00001;Sample savings;;Credit;0,50;EUR;Interest;;10,50",
    ].join("\n");
    const savingSource = service.imports.previewImport(owner, { content: savings, order: "ascending" }).sources[0];
    service.imports.importBalances(owner, {
      content: savings,
      order: "ascending",
      selections: [
        {
          sourceKey: "1",
          newAccount: { name: "Sample savings", type: "savings" },
          extendOpening: false,
          entries: savingSource.balances.map((entry) => ({ date: entry.date, expectedCents: null })),
        },
      ],
    });
    expect(service.transactions.activity(owner, "2025-01-01", "2025-01-04")).toMatchObject({
      incomeCents: 10050,
      spendingCents: 0,
      excludedCount: 4,
    });
    expect(
      service.transactions.transactionList(owner, {}).entries.filter((entry) => entry.automaticTransfer),
    ).toHaveLength(4);
    expect(service.budget.dashboard(owner, "all", "2025-01-04").end.totalCents).toBe(10050);
  });
  it("does not mistake interest, opposite directions or external payments for internal savings transfers", () => {
    expect(savingsTransferAccount("Naar Oranje spaarrekening F00000002", -100)).toBe("F00000002");
    expect(savingsTransferAccount("From Orange savings account S000-00001", 100)).toBe("S000-00001");
    expect(savingsTransferAccount("To savings account S00000001", -100)).toBe("S00000001");
    expect(savingsTransferAccount("Naar Oranje spaarrekening S00000001", 100)).toBeNull();
    expect(savingsTransferAccount("Van Oranje spaarrekening S00000001", -100)).toBeNull();
    expect(savingsTransferAccount("Interest savings account S00000001", 100)).toBeNull();
    expect(savingsTransferAccount("Sample payment mentioning spaarrekening S00000001", -100)).toBeNull();
    expect(savingsTransferAccount("Naar Oranje spaarrekening invalid", -100)).toBeNull();
    expect(savingsTransferAccount("Naar Oranje spaarrekening S00000001", 0)).toBeNull();
  });
  it("imports balance-free historical savings from an explicit closing balance", () => {
    const content = [
      "Datum;Omschrijving;Rekening;Rekening naam;Tegenrekening;Af Bij;Bedrag;Valuta;Saldo na mutatie",
      "20250102;Sample deposit;DEMO0003;Sample pot A;DEMO0001;Bij;10,00;EUR;",
      "20250101;Sample deposit;DEMO0003;Sample pot A;DEMO0001;Bij;20,00;EUR;",
      "20250101;Sample deposit;DEMO0003;Sample pot B;DEMO0001;Bij;50,00;EUR;",
    ].join("\n");
    const preview = service.imports.previewImport(owner, { content, order: "descending" });
    expect(preview.sources.every((source) => source.needsBalance)).toBe(true);
    expect(service.accounts.data(owner).accounts).toHaveLength(0);
    const anchors = { "1": 3000, "2": 5000 };
    const resolved = service.imports.previewImport(owner, { content, order: "descending", anchors });
    const selected: FinanceImportSelection[] = resolved.sources.map((source) => ({
      sourceKey: source.sourceKey,
      newAccount: { name: source.suggestedName!, type: "savings" },
      extendOpening: false,
      entries: source.balances.map((entry) => ({ date: entry.date, expectedCents: null })),
    }));
    expect(
      service.imports.importBalances(owner, { content, order: "descending", anchors, selections: selected })
        .transactionsInserted,
    ).toBe(3);
    expect(service.accounts.data(owner).accounts).toHaveLength(2);
    expect(service.budget.dashboard(owner, "all", "2025-01-02").end.savingsCents).toBe(8000);
    expect(service.accounts.data(owner).observations.map((entry) => entry.balanceCents)).toEqual([2000, 5000, 3000]);
    expect(() => service.imports.importBalances(other, { content, order: "descending", selections: selected })).toThrow(
      "finance.import.selection",
    );
  });
  it("preserves repeated identical transactions and safely replaces corrected days", () => {
    const content = [
      "Datum;Rekening;Af Bij;Bedrag (EUR);Saldo na mutatie",
      "20250101;DEMO0004;Bij;10,00;10,00",
      "20250101;DEMO0004;Af;10,00;0,00",
      "20250101;DEMO0004;Bij;10,00;10,00",
      "20250101;DEMO0004;Af;10,00;0,00",
    ].join("\n");
    const newSelection: FinanceImportSelection = {
      sourceKey: "1",
      newAccount: { name: "Sample repeated", type: "current" },
      extendOpening: false,
      entries: [{ date: "2025-01-01", expectedCents: null }],
    };
    expect(
      service.imports.importBalances(owner, { content, order: "ascending", selections: [newSelection] })
        .transactionsInserted,
    ).toBe(4);
    const account = service.accounts.data(owner).accounts[0];
    const repeat = {
      sourceKey: "1",
      accountId: account.id,
      extendOpening: false,
      entries: [{ date: "2025-01-01", expectedCents: 0 }],
    };
    expect(
      service.imports.importBalances(owner, { content, order: "ascending", selections: [repeat] }).transactionsInserted,
    ).toBe(0);
    expect(service.transactions.activity(owner, "2025-01-01", "2025-01-01")).toMatchObject({
      incomeCents: 2000,
      spendingCents: 2000,
    });
    const corrected = content.replace(/10,00;0,00$/, "5,00;5,00");
    expect(
      service.imports.importBalances(owner, { content: corrected, order: "ascending", selections: [repeat] }),
    ).toMatchObject({ transactionsInserted: 1, transactionsRemoved: 1, updated: 1 });
    expect(service.transactions.transactionList(owner, {}).total).toBe(4);
    expect(service.transactions.activity(owner, "2025-01-01", "2025-01-01")).toMatchObject({
      incomeCents: 2000,
      spendingCents: 1500,
    });
  });
  it("matches Dutch IBAN and legacy counteraccount formats within one user", () => {
    expect(accountNumberKey(owner, "NL00INGB0000000001")).toBe(accountNumberKey(owner, "1"));
    expect(accountNumberKey(owner, "NL00INGB0000000001")).not.toBe(accountNumberKey(owner, "NL00RABO0000000001"));
    expect(accountNumberKey(owner, "NL00ABNA0000000001")).not.toBe(accountNumberKey(owner, "NL00RABO0000000001"));
    expect(accountNumberKey(owner, "DEMO0001")).not.toBe(accountNumberKey(other, "DEMO0001"));
  });
  it("matches known sources and makes repeat and overlapping imports idempotent", () => {
    initial();
    const preview = service.imports.previewImport(owner, { content: csv, order: "ascending" });
    const selected = preview.sources.map((source) => ({
      sourceKey: source.sourceKey,
      accountId: source.matchedAccountId!,
      extendOpening: false,
      entries: source.balances.map((entry) => ({ date: entry.date, expectedCents: entry.balanceCents })),
    }));
    expect(selected.every((selection) => selection.accountId > 0)).toBe(true);
    expect(JSON.stringify(preview)).not.toContain("DEMO0001");
    expect(JSON.stringify(preview)).not.toContain("Sample purchase");
    expect(
      service.imports.importBalances(owner, { content: csv, order: "ascending", selections: selected })
        .transactionsInserted,
    ).toBe(0);
    const overlap = csv.split("\n").slice(0, 1).concat(csv.split("\n").slice(2)).join("\n");
    const subset = service.imports
      .previewImport(owner, { content: overlap, order: "ascending" })
      .sources.map((source) => ({
        sourceKey: source.sourceKey,
        accountId: source.matchedAccountId!,
        extendOpening: false,
        entries: source.balances.map((entry) => ({ date: entry.date, expectedCents: entry.balanceCents })),
      }));
    expect(
      service.imports.importBalances(owner, { content: overlap, order: "ascending", selections: subset })
        .transactionsInserted,
    ).toBe(0);
    expect(service.transactions.transactionList(owner, {}).total).toBe(4);
    expect(
      service.imports.previewImport(other, { content: csv, order: "ascending" }).sources[0].matchedAccountId,
    ).toBeUndefined();
  });
  it("prevents importing the same bank source into a second account", () => {
    initial();
    expect(() => initial()).toThrow("finance.import.mappingConflict");
    expect(service.accounts.data(owner).accounts).toHaveLength(2);
    expect(service.transactions.transactionList(owner, {}).total).toBe(4);
  });
  it("keeps transaction imports limited to selected dates", () => {
    const selected = selections();
    selected[0].entries = selected[0].entries.slice(0, 1);
    service.imports.importBalances(owner, { content: csv, order: "ascending", selections: selected.slice(0, 1) });
    expect(service.transactions.transactionList(owner, {}).total).toBe(1);
    expect(service.transactions.activity(owner, "2025-01-01", "2025-01-03").incomeCents).toBe(10000);
  });
  it("applies stored transfer overrides without altering balances", () => {
    initial();
    const transaction = service.transactions
      .transactionList(owner, {})
      .entries.find((entry) => entry.name === "Sample shop")!;
    const total = service.budget.dashboard(owner, "all", "2025-01-03").end.totalCents;
    overrideTransfer(transaction.id, true);
    expect(service.transactions.activity(owner, "2025-01-01", "2025-01-03").spendingCents).toBe(0);
    overrideTransfer(transaction.id, null);
    expect(service.transactions.activity(owner, "2025-01-01", "2025-01-03").spendingCents).toBe(1000);
    expect(service.budget.dashboard(owner, "all", "2025-01-03").end.totalCents).toBe(total);
  });
  it("paginates deterministically and rejects invalid filters", () => {
    initial();
    const account = service.accounts.data(owner).accounts[0];
    for (let index = 0; index < 53; index++)
      db.insert(financeTransactions)
        .values({
          accountId: account.id,
          date: "2025-01-03",
          amountCents: -100,
          name: "Sample",
          description: "",
          fingerprint: `sample-${index}`,
        })
        .run();
    const first = service.transactions.transactionList(owner, { page: 1 });
    const second = service.transactions.transactionList(owner, { page: 2 });
    expect(first.entries).toHaveLength(50);
    expect(second.entries).toHaveLength(7);
    expect(new Set([...first.entries, ...second.entries].map((entry) => entry.id)).size).toBe(57);
    expect(() => service.transactions.transactionList(owner, { page: -1 })).toThrow();
    expect(() => service.transactions.transactionList(owner, { start: "2025-02-01", end: "2025-01-01" })).toThrow();
  });
});
