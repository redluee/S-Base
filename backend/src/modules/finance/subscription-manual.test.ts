import { beforeAll, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { financeTransactions } from "../../db/schema";
import { FinanceService } from "./index";
import { month, useSubscriptionFixture } from "./subscription-test-fixture";

const { service, ids, http } = useSubscriptionFixture("subscription-manual");
let owner: number, other: number, forbidden: number;
beforeAll(() => {
  ({ owner, other, forbidden } = ids);
});

describe("Manual subscriptions", () => {
  function payment(userId: number, amountCents = -2400, name = "Sample manual", transferOverride = false) {
    const account = service.accounts.createAccount(userId, {
      name: "Sample account",
      type: "current",
      openingDate: "2020-01-01",
      openingBalanceCents: 100000,
    });
    return db
      .insert(financeTransactions)
      .values({
        accountId: account.id,
        fingerprint: `manual-${account.id}`,
        date: month(0),
        amountCents,
        name,
        description: "Sample description",
        transferOverride,
      })
      .returning()
      .get();
  }
  it("adds one payment, retains its frequency and includes irregular future imports without duplicates", async () => {
    const transaction = payment(owner);
    expect(service.subscriptions.list(owner).entries).toEqual([]);
    const response = await http(owner, "/subscriptions", "POST", { transactionId: transaction.id, cadence: "yearly" });
    expect(response.status).toBe(200);
    expect(new FinanceService().subscriptions.list(owner)).toMatchObject({ monthlyCents: 200, totalCents: 2400 });
    db.insert(financeTransactions)
      .values({
        accountId: transaction.accountId,
        fingerprint: "manual-extra",
        date: month(-2),
        amountCents: -2000,
        name: "  SAMPLE manual  ",
        description: "",
      })
      .run();
    service.subscriptions.addSubscription(owner, { transactionId: transaction.id, cadence: "yearly" });
    const report = service.subscriptions.list(owner);
    expect(report.entries).toHaveLength(1);
    expect(report.entries[0]).toMatchObject({
      cadence: "yearly",
      monthlyCents: 200,
      totalCents: 4400,
      paymentCount: 2,
    });
    expect(service.subscriptions.subscriptionTransactions(owner, report.entries[0].id).total).toBe(2);
    service.subscriptions.renameSubscription(owner, { id: report.entries[0].id, name: "Sample renamed" });
    service.subscriptions.excludeSubscription(owner, { id: report.entries[0].id });
    expect(service.subscriptions.list(owner).entries).toEqual([]);
    service.subscriptions.addSubscription(owner, { transactionId: transaction.id, cadence: "quarterly" });
    expect(service.subscriptions.list(owner).entries[0]).toMatchObject({
      name: "Sample renamed",
      cadence: "quarterly",
      monthlyCents: 800,
    });
  });
  it("persists irregular selection, recalculates imports and can switch back to a fixed cadence", async () => {
    const transaction = payment(owner);
    db.insert(financeTransactions)
      .values([
        {
          accountId: transaction.accountId,
          fingerprint: "irregular-old",
          date: month(-3),
          amountCents: -1200,
          name: " SAMPLE manual ",
          description: "",
        },
        {
          accountId: transaction.accountId,
          fingerprint: "irregular-credit",
          date: month(-1),
          amountCents: 9000,
          name: transaction.name,
          description: "",
        },
      ])
      .run();
    expect(
      (await http(owner, "/subscriptions", "POST", { transactionId: transaction.id, cadence: "irregular" })).status,
    ).toBe(200);
    let report = new FinanceService().subscriptions.list(owner);
    expect(report.entries[0]).toMatchObject({
      cadence: "irregular",
      monthlyCents: 900,
      totalCents: 3600,
      paymentCount: 2,
      active: true,
    });
    expect(service.subscriptions.subscriptionTransactions(owner, report.entries[0].id).total).toBe(2);
    db.insert(financeTransactions)
      .values({
        accountId: transaction.accountId,
        fingerprint: "irregular-new",
        date: month(-2),
        amountCents: -800,
        name: transaction.name,
        description: "",
      })
      .run();
    report = service.subscriptions.list(owner);
    expect(report.monthlyCents).toBe(1100);
    service.subscriptions.renameSubscription(owner, { id: report.entries[0].id, name: "Sample irregular" });
    expect(service.subscriptions.list(owner).entries[0].cadence).toBe("irregular");
    service.subscriptions.addSubscription(owner, { transactionId: transaction.id, cadence: "monthly" });
    expect(service.subscriptions.list(owner).entries[0]).toMatchObject({ cadence: "monthly", monthlyCents: 2400 });
  });
  it("recalculates merged irregular histories using all payments and the combined month range", () => {
    const first = payment(owner, -1200, "Sample previous");
    const second = payment(owner, -2400, "Sample replacement");
    db.update(financeTransactions)
      .set({ date: month(-3) })
      .where(eq(financeTransactions.id, first.id))
      .run();
    service.subscriptions.addSubscription(owner, { transactionId: first.id, cadence: "irregular" });
    service.subscriptions.addSubscription(owner, { transactionId: second.id, cadence: "irregular" });
    const entries = service.subscriptions.list(owner).entries;
    const original = entries.find((entry) => entry.accountId === first.accountId)!;
    const replacement = entries.find((entry) => entry.accountId === second.accountId)!;
    service.subscriptions.mergeSubscriptions(owner, { id: original.id, targetId: replacement.id });
    expect(service.subscriptions.list(owner)).toMatchObject({ monthlyCents: 900, totalCents: 3600 });
    expect(service.subscriptions.list(owner).entries[0]).toMatchObject({ cadence: "irregular", paymentCount: 2 });
  });
  it("rejects foreign payments, income, transfers, unnamed payments, invalid cadence and unauthorized requests", async () => {
    const foreign = payment(other);
    expect(
      (await http(owner, "/subscriptions", "POST", { transactionId: foreign.id, cadence: "monthly" })).status,
    ).toBe(404);
    for (const transaction of [
      payment(owner, 1000),
      payment(owner, -1000, "Sample transfer", true),
      payment(owner, -1000, " "),
    ]) {
      expect(
        (await http(owner, "/subscriptions", "POST", { transactionId: transaction.id, cadence: "monthly" })).status,
      ).toBe(400);
    }
    const transaction = payment(owner);
    expect(
      (await http(owner, "/subscriptions", "POST", { transactionId: transaction.id, cadence: "daily" })).status,
    ).toBe(400);
    expect(
      (await http(null, "/subscriptions", "POST", { transactionId: transaction.id, cadence: "monthly" })).status,
    ).toBe(401);
    expect(
      (await http(forbidden, "/subscriptions", "POST", { transactionId: transaction.id, cadence: "monthly" })).status,
    ).toBe(403);
  });
  it("searches eligible payments before pagination and isolates candidate history by owner", () => {
    const eligible = payment(owner);
    payment(owner, 1200);
    payment(owner, -1000, "Sample transfer", true);
    payment(other);
    const result = service.transactions.transactionList(owner, {
      subscriptionCandidate: "true",
      search: "DESCRIPTION",
    });
    expect(result.total).toBe(1);
    expect(result.entries[0].id).toBe(eligible.id);
    expect(
      service.transactions.transactionList(owner, { subscriptionCandidate: "true", search: "missing" }).total,
    ).toBe(0);
  });
});
