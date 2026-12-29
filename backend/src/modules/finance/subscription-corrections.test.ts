import { beforeAll, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import db, { sqlite } from "../../db/client";
import { financeSubscriptionPreferences, financeTransactions } from "../../db/schema";
import { FinanceService } from "./index";
import { month, useSubscriptionFixture } from "./subscription-test-fixture";
import { today } from "./validation";

const { service, ids, addSubscription, http } = useSubscriptionFixture("subscription-corrections");
let owner: number, other: number, forbidden: number;
beforeAll(() => {
  ({ owner, other, forbidden } = ids);
});

describe("Subscription corrections", () => {
  it("persists renamed subscriptions without changing transaction names", () => {
    const entry = addSubscription(owner, "Sample original");
    const before = db.select().from(financeTransactions).all();
    service.subscriptions.renameSubscription(owner, { id: entry.id, name: "  Sample custom name  " });
    expect(new FinanceService().subscriptions.list(owner).entries[0]).toMatchObject({
      id: entry.id,
      name: "Sample custom name",
      totalCents: 2000,
    });
    expect(db.select().from(financeTransactions).all()).toEqual(before);
    expect(() => service.subscriptions.renameSubscription(owner, { id: entry.id, name: " " })).toThrow();
    expect(() => service.subscriptions.renameSubscription(owner, { id: entry.id, name: "a".repeat(121) })).toThrow();
  });
  it("merges names and accounts, sums history and uses the latest payment for monthly costs", () => {
    const original = addSubscription(owner, "Sample original", -1000, -2);
    const replacement = addSubscription(owner, "Sample replacement", -1800);
    const before = db.select().from(financeTransactions).all();
    service.subscriptions.mergeSubscriptions(owner, { id: original.id, targetId: replacement.id });
    const report = new FinanceService().subscriptions.list(owner);
    expect(report.entries).toHaveLength(1);
    expect(report.entries[0]).toMatchObject({
      id: replacement.id,
      name: "Sample replacement",
      totalCents: 5600,
      paymentCount: 4,
      monthlyCents: 1800,
    });
    expect(report.entries[0].accountIds.sort()).toEqual([original.accountId, replacement.accountId].sort());
    expect(report.monthlyCents).toBe(1800);
    expect(db.select().from(financeTransactions).all()).toEqual(before);
    service.subscriptions.renameSubscription(owner, { id: replacement.id, name: "Sample merged" });
    expect(service.subscriptions.list(owner).entries[0].name).toBe("Sample merged");
  });
  it("supports merging groups again and excluding all their sources permanently", () => {
    const first = addSubscription(owner, "Sample first");
    const second = addSubscription(owner, "Sample second");
    const third = addSubscription(owner, "Sample third");
    service.subscriptions.mergeSubscriptions(owner, { id: first.id, targetId: second.id });
    service.subscriptions.mergeSubscriptions(owner, { id: second.id, targetId: third.id });
    expect(service.subscriptions.list(owner).entries[0].sourceKeys).toHaveLength(3);
    expect(service.subscriptions.list(owner).totalCents).toBe(6000);
    const before = db.select().from(financeTransactions).all();
    service.subscriptions.excludeSubscription(owner, { id: third.id });
    expect(new FinanceService().subscriptions.list(owner)).toMatchObject({
      entries: [],
      totalCents: 0,
      monthlyCents: 0,
    });
    expect(db.select().from(financeTransactions).all()).toEqual(before);
    db.insert(financeTransactions)
      .values({
        accountId: first.accountId,
        fingerprint: "excluded-new-payment",
        date: month(-2),
        amountCents: -1000,
        name: "Sample first",
        description: "",
      })
      .run();
    expect(service.subscriptions.list(owner).entries).toEqual([]);
    expect(service.transactions.transactionList(owner, {}).total).toBe(7);
  });
  it("deactivates without losing history and can be reactivated", async () => {
    const entry = addSubscription(owner, "Sample subscription");
    const before = db.select().from(financeTransactions).all();
    expect((await http(owner, "/subscriptions/inactive", "PUT", { id: entry.id, inactive: true })).status).toBe(200);
    service.subscriptions.renameSubscription(owner, { id: entry.id, name: "Sample renamed" });
    const report = new FinanceService().subscriptions.list(owner);
    expect(report).toMatchObject({ monthlyCents: 0, totalCents: 2000 });
    expect(report.entries[0]).toMatchObject({ active: false, inactive: true, name: "Sample renamed", paymentCount: 2 });
    expect(service.subscriptions.subscriptionTransactions(owner, entry.id).total).toBe(2);
    expect(db.select().from(financeTransactions).all()).toEqual(before);
    expect((await http(owner, "/subscriptions/inactive", "PUT", { id: entry.id, inactive: false })).status).toBe(200);
    expect(service.subscriptions.list(owner)).toMatchObject({ monthlyCents: 1000 });
    expect(service.subscriptions.list(owner).entries[0]).toMatchObject({ active: true, inactive: false });
    expect((await http(owner, "/subscriptions/inactive", "PUT", { id: entry.id, inactive: "true" })).status).toBe(400);
  });
  it("reactivates merged irregular subscriptions only for newly imported matching debits", () => {
    const first = addSubscription(owner, "Sample previous", -1000, -1);
    const second = addSubscription(owner, "Sample current", -1000, -1);
    const previousTransaction = service.subscriptions.subscriptionTransactions(owner, first.id).entries[0];
    service.subscriptions.addSubscription(owner, { transactionId: previousTransaction.id, cadence: "irregular" });
    const transaction = service.subscriptions.subscriptionTransactions(owner, second.id).entries[0];
    service.subscriptions.addSubscription(owner, { transactionId: transaction.id, cadence: "irregular" });
    service.subscriptions.mergeSubscriptions(owner, { id: first.id, targetId: second.id });
    service.subscriptions.renameSubscription(owner, { id: second.id, name: "Sample custom" });
    const importPayment = (date: string, name: string, direction = "Af", description = "Sample payment") => {
      const csv = `Datum;Naam / Omschrijving;Rekening;Af Bij;Bedrag (EUR);Mededelingen;Saldo na mutatie\n${date.replaceAll("-", "")};${name};DEMO0001;${direction};10,00;${description};100,00`;
      const preview = service.imports.previewImport(owner, { content: csv, order: "descending" });
      const existing = service.accounts
        .data(owner)
        .observations.find((entry) => entry.accountId === first.accountId && entry.date === date);
      return service.imports.importBalances(owner, {
        content: csv,
        order: "descending",
        selections: [
          {
            sourceKey: preview.sources[0].sourceKey,
            accountId: first.accountId,
            extendOpening: false,
            entries: [{ date, expectedCents: existing?.balanceCents ?? null }],
          },
        ],
      });
    };
    importPayment(month(-3), "Sample previous");
    service.subscriptions.setSubscriptionInactive(owner, { id: second.id, inactive: true });
    expect(importPayment(month(-3), "Sample previous").transactionsInserted).toBe(0);
    expect(service.subscriptions.list(owner).monthlyCents).toBe(0);
    importPayment(month(-4), "Sample unrelated");
    importPayment(month(-5), "Sample previous", "Bij");
    expect(importPayment(month(-7), "Sample previous").transactionsInserted).toBe(1);
    importPayment(month(-6), "Sample previous", "Af", "Naar Oranje Spaarrekening A12345678");
    expect(service.subscriptions.list(owner).entries.find((entry) => entry.id === second.id)!.inactive).toBe(true);
    expect(importPayment(today(), " SAMPLE previous ").transactionsInserted).toBe(1);
    const report = new FinanceService().subscriptions.list(owner);
    expect(report.entries.find((entry) => entry.id === second.id)).toMatchObject({
      inactive: false,
      active: true,
      name: "Sample custom",
      cadence: "irregular",
    });
    expect(report.monthlyCents).toBeGreaterThan(0);
    expect(
      db
        .select()
        .from(financeSubscriptionPreferences)
        .where(eq(financeSubscriptionPreferences.userId, owner))
        .all()
        .every((rule) => !rule.inactive),
    ).toBe(true);
  });
});

describe("Merging several subscriptions at once", () => {
  const preferences = () =>
    db
      .select()
      .from(financeSubscriptionPreferences)
      .where(eq(financeSubscriptionPreferences.userId, owner))
      .all()
      .sort((a, b) => a.sourceKey.localeCompare(b.sourceKey));

  it("merges every selected subscription into the first and renames it in one step", () => {
    const first = addSubscription(owner, "Sample first", -1000, -2);
    const second = addSubscription(owner, "Sample second", -1800);
    const third = addSubscription(owner, "Sample third", -500, -1);
    const kept = addSubscription(owner, "Sample kept");
    const before = db.select().from(financeTransactions).all();
    expect(
      service.subscriptions.mergeManySubscriptions(owner, { ids: [second.id, first.id, third.id], name: " Merged " }),
    ).toEqual({ success: true });
    const report = new FinanceService().subscriptions.list(owner);
    expect(report.entries).toHaveLength(2);
    const merged = report.entries.find((entry) => entry.id === second.id)!;
    expect(merged).toMatchObject({ name: "Merged", totalCents: 6600, paymentCount: 6 });
    expect(merged.sourceKeys.sort()).toEqual([...first.sourceKeys, ...second.sourceKeys, ...third.sourceKeys].sort());
    expect(report.entries.find((entry) => entry.id === kept.id)?.name).toBe("Sample kept");
    expect(db.select().from(financeTransactions).all()).toEqual(before);
  });

  it("keeps the first subscription's name without a new name", () => {
    const first = addSubscription(owner, "Sample first");
    const second = addSubscription(owner, "Sample second");
    service.subscriptions.renameSubscription(owner, { id: first.id, name: "Sample custom" });
    service.subscriptions.mergeManySubscriptions(owner, { ids: [first.id, second.id] });
    expect(service.subscriptions.list(owner).entries).toMatchObject([{ id: first.id, name: "Sample custom" }]);
  });

  it("rejects invalid selections and unknown or foreign subscriptions without changing anything", () => {
    const first = addSubscription(owner, "Sample first");
    const second = addSubscription(owner, "Sample second");
    const foreign = addSubscription(other, "Sample foreign");
    const before = preferences();
    const cases: [unknown, string][] = [
      [{ ids: [first.id] }, "finance.subscriptions.invalidSelection"],
      [{ ids: [first.id, first.id] }, "finance.subscriptions.invalidSelection"],
      [{ ids: [first.id, "invalid"] }, "finance.subscriptions.invalidSelection"],
      [{ ids: "nope" }, "finance.subscriptions.invalidSelection"],
      [{ ids: [first.id, second.id], name: " " }, "finance.invalidName"],
      [{ ids: [first.id, second.id, foreign.id] }, "finance.subscriptionNotFound"],
      [{ ids: [first.id, "f".repeat(64)] }, "finance.subscriptionNotFound"],
    ];
    for (const [body, key] of cases)
      expect(() => service.subscriptions.mergeManySubscriptions(owner, body)).toThrow(key);
    expect(preferences()).toEqual(before);
    expect(service.subscriptions.list(other).entries).toMatchObject([{ id: foreign.id, name: "Sample foreign" }]);
  });

  it("rolls back every change when a write fails halfway", () => {
    const first = addSubscription(owner, "Sample first");
    const second = addSubscription(owner, "Sample second");
    const third = addSubscription(owner, "Sample third");
    service.subscriptions.renameSubscription(owner, { id: first.id, name: "Sample custom" });
    const before = preferences();
    sqlite.run(
      `CREATE TEMP TRIGGER fail_merge BEFORE INSERT ON finance_subscription_preferences WHEN NEW.source_key = '${third.sourceKeys[0]}' BEGIN SELECT RAISE(ABORT, 'merge failed'); END`,
    );
    try {
      expect(() =>
        service.subscriptions.mergeManySubscriptions(owner, { ids: [first.id, second.id, third.id], name: "Merged" }),
      ).toThrow("merge failed");
    } finally {
      sqlite.run("DROP TRIGGER fail_merge");
    }
    expect(preferences()).toEqual(before);
    expect(service.subscriptions.list(owner).entries).toHaveLength(3);
  });

  it("merges through HTTP and validates the request body", async () => {
    const first = addSubscription(owner, "Sample first");
    const second = addSubscription(owner, "Sample second");
    const foreign = addSubscription(other, "Sample foreign");
    const merge = (userId: number | null, body: unknown) => http(userId, "/subscriptions/merge-many", "POST", body);
    expect((await merge(null, { ids: [first.id, second.id] })).status).toBe(401);
    expect((await merge(forbidden, { ids: [first.id, second.id] })).status).toBe(403);
    for (const body of [
      { ids: [first.id] },
      { ids: [first.id, 5] },
      { name: "Merged" },
      { ids: [first.id, second.id], name: 5 },
    ])
      expect(await (await merge(owner, body)).json()).toEqual({ error: "common.invalidRequest" });
    const notFound = await merge(owner, { ids: [first.id, foreign.id] });
    expect(notFound.status).toBe(404);
    expect(await notFound.json()).toEqual({ error: "finance.subscriptionNotFound" });
    const response = await merge(owner, { ids: [first.id, second.id], name: "Merged" });
    expect(response.status).toBe(200);
    expect(service.subscriptions.list(owner).entries).toMatchObject([
      { id: first.id, name: "Merged", paymentCount: 4 },
    ]);
  });
});
