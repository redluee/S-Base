import { beforeAll, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { financeSubscriptionPreferences, financeTransactions } from "../../db/schema";
import { FinanceService } from "./index";
import { month, useSubscriptionFixture } from "./subscription-test-fixture";

const { service, ids, addSubscription, http } = useSubscriptionFixture("subscription-history");
let owner: number, other: number, forbidden: number;
beforeAll(() => {
  ({ owner, other, forbidden } = ids);
});

describe("Subscription corrections", () => {
  it("isolates all mutations to the session owner and enforces module access", async () => {
    const own = addSubscription(owner, "Sample own");
    const foreign = addSubscription(other, "Sample foreign");
    const requests = [
      ["/subscriptions/name", "PUT", { id: foreign.id, name: "Changed" }],
      ["/subscriptions/inactive", "PUT", { id: foreign.id, inactive: true }],
      ["/subscriptions/merge-many", "POST", { ids: [own.id, foreign.id] }],
      ["/subscriptions", "DELETE", { id: foreign.id }],
    ] as const;
    for (const [path, method, body] of requests) {
      expect((await http(null, path, method, body)).status).toBe(401);
      expect((await http(forbidden, path, method, body)).status).toBe(403);
      expect((await http(owner, path, method, body)).status).toBe(404);
    }
    expect(service.subscriptions.list(other).entries[0].name).toBe("Sample foreign");
    expect((await http(owner, "/subscriptions/name", "PUT", { id: own.id, name: "Updated" })).status).toBe(200);
    expect(service.subscriptions.list(owner).entries[0].name).toBe("Updated");
    expect((await http(owner, "/subscriptions/merge-many", "POST", { ids: [own.id, own.id] })).status).toBe(400);
    expect((await http(owner, "/subscriptions", "DELETE", { id: "invalid" })).status).toBe(400);
    expect((await http(owner, "/subscriptions", "DELETE", { id: own.id })).status).toBe(200);
    expect(service.subscriptions.list(owner).entries).toEqual([]);
  });
  it("merges through HTTP and keeps the chosen custom name on later imported history", async () => {
    const first = addSubscription(owner, "Sample first");
    const second = addSubscription(owner, "Sample second");
    service.subscriptions.renameSubscription(owner, { id: second.id, name: "Sample custom" });
    expect((await http(owner, "/subscriptions/merge-many", "POST", { ids: [second.id, first.id] })).status).toBe(200);
    db.insert(financeTransactions)
      .values({
        accountId: first.accountId,
        fingerprint: "merged-import-history",
        date: month(-2),
        amountCents: -900,
        name: "Sample first",
        description: "",
      })
      .run();
    const report = new FinanceService().subscriptions.list(owner);
    expect(report.entries).toHaveLength(1);
    expect(report.entries[0]).toMatchObject({
      id: second.id,
      name: "Sample custom",
      paymentCount: 5,
      totalCents: 4900,
      monthlyCents: 1000,
      firstDate: month(-2),
    });
  });
  it("returns only subscription payments after renaming and merging, newest first", () => {
    const first = addSubscription(owner, "Sample first", -1000, -2);
    const second = addSubscription(owner, "Sample second", -1800);
    addSubscription(owner, "Sample unrelated");
    addSubscription(other, "Sample first");
    db.insert(financeTransactions)
      .values([
        {
          accountId: first.accountId,
          fingerprint: "history-income",
          date: month(0),
          amountCents: 1000,
          name: "Sample first",
          description: "",
        },
        {
          accountId: first.accountId,
          fingerprint: "history-transfer",
          date: month(0),
          amountCents: -1000,
          name: "Sample first",
          description: "",
          transferOverride: true,
        },
      ])
      .run();
    service.subscriptions.mergeSubscriptions(owner, { id: first.id, targetId: second.id });
    service.subscriptions.renameSubscription(owner, { id: second.id, name: "Custom label" });
    const result = service.subscriptions.subscriptionTransactions(owner, second.id);
    expect(result.total).toBe(4);
    expect(result.entries.map((entry) => entry.date)).toEqual([month(0), month(-1), month(-2), month(-3)]);
    expect(result.entries.map((entry) => entry.name)).toEqual([
      "Sample second",
      "Sample second",
      "Sample first",
      "Sample first",
    ]);
    expect(result.entries.reduce((sum, entry) => sum - entry.amountCents, 0)).toBe(5600);
    expect(service.subscriptions.subscriptionTransactions(owner, second.id, { page: 2 }).entries).toEqual([]);
    expect(() => service.subscriptions.subscriptionTransactions(owner, second.id, { page: 0 })).toThrow();
  });
  it("paginates long subscription histories without omissions", () => {
    const entry = addSubscription(owner, "Sample long history");
    for (let offset = -2; offset >= -54; offset--) {
      db.insert(financeTransactions)
        .values({
          accountId: entry.accountId,
          fingerprint: `history-${offset}`,
          date: month(offset),
          amountCents: -1000,
          name: " Sample  long history ",
          description: "",
        })
        .run();
    }
    const first = service.subscriptions.subscriptionTransactions(owner, entry.id);
    const second = service.subscriptions.subscriptionTransactions(owner, entry.id, { page: 2 });
    expect(first).toMatchObject({ total: 55, page: 1, pageSize: 50 });
    expect(first.entries).toHaveLength(50);
    expect(second.entries).toHaveLength(5);
    expect(new Set([...first.entries, ...second.entries].map((entry) => entry.id)).size).toBe(55);
  });
  it("protects subscription history through session and module permissions", async () => {
    const own = addSubscription(owner, "Sample own");
    const foreign = addSubscription(other, "Sample foreign");
    const get = (userId: number | null, id: string, query = "") =>
      http(userId, `/subscriptions/${id}/transactions${query}`, "GET");
    expect((await get(null, own.id)).status).toBe(401);
    expect((await get(forbidden, own.id)).status).toBe(403);
    expect((await get(owner, foreign.id)).status).toBe(404);
    expect((await get(owner, "invalid")).status).toBe(400);
    expect((await get(owner, own.id, "?page=invalid")).status).toBe(400);
    const response = await get(owner, own.id);
    expect(response.status).toBe(200);
    expect(await response.json()).toMatchObject({ total: 2, page: 1, pageSize: 50 });
  });
  it("clears corrections on finance reset while preserving another user's corrections", () => {
    const own = addSubscription(owner, "Sample own");
    const foreign = addSubscription(other, "Sample foreign");
    service.subscriptions.excludeSubscription(owner, { id: own.id });
    service.subscriptions.renameSubscription(other, { id: foreign.id, name: "Sample custom" });
    service.transactions.resetFinance(owner, { confirmation: "DELETE_FINANCE" });
    expect(
      db.select().from(financeSubscriptionPreferences).where(eq(financeSubscriptionPreferences.userId, owner)).all(),
    ).toEqual([]);
    expect(service.subscriptions.list(other).entries[0].name).toBe("Sample custom");
  });
});
