import { FINANCE_CUSTOM_PERIOD_MIN_DAYS } from "../../shared/finance";
import { beforeAll, beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import {
  financeAccounts,
  financeSettings,
  financeSubscriptionPreferences,
  financeTransactions,
  users,
} from "../../db/schema";
import { setupTestDb } from "../../test-utils";
import { FinanceService } from "./index";

const service = new FinanceService();
let owner: number, other: number, accountId: number;

function payment(name: string, date: string, amountCents = -1000, transferOverride = false, targetAccount = accountId) {
  return db
    .insert(financeTransactions)
    .values({
      accountId: targetAccount,
      fingerprint: `${name}-${date}-${targetAccount}`,
      name,
      date,
      amountCents,
      description: "",
      transferOverride,
    })
    .returning()
    .get();
}

beforeAll(async () => {
  await setupTestDb();
  owner = db
    .insert(users)
    .values({ username: "budget-subscriptions-owner", pswdHash: "unused" })
    .returning()
    .get().userId;
  other = db
    .insert(users)
    .values({ username: "budget-subscriptions-other", pswdHash: "unused" })
    .returning()
    .get().userId;
});

beforeEach(() => {
  for (const userId of [owner, other]) {
    db.delete(financeSubscriptionPreferences).where(eq(financeSubscriptionPreferences.userId, userId)).run();
    db.delete(financeSettings).where(eq(financeSettings.userId, userId)).run();
    db.delete(financeAccounts).where(eq(financeAccounts.userId, userId)).run();
  }
  accountId = service.accounts.createAccount(owner, {
    name: "Sample account",
    type: "current",
    openingDate: "2024-01-01",
    openingBalanceCents: 100000,
  }).id;
  service.budget.setMonthlyBudget(owner, { monthlyBudgetCents: 5000 });
});

describe("Monthly budget excluding subscriptions", () => {
  it("paginates eligible expenses and validates filters", () => {
    for (let index = 0; index < 51; index++) payment(`Sample shop ${index}`, "2025-02-02", -100);
    const first = service.budget.budgetTransactions(owner, { date: "2025-02-02" });
    const second = service.budget.budgetTransactions(owner, { date: "2025-02-02", page: "2" });
    expect(first.total).toBe(51);
    expect(first.entries).toHaveLength(50);
    expect(second.entries).toHaveLength(1);
    expect(new Set([...first.entries, ...second.entries].map((entry) => entry.id)).size).toBe(51);
    expect(service.budget.budgetTransactions(owner, { date: "2025-03-01" }).total).toBe(0);
    for (const page of [0, -1, 1.5, "invalid", 100001])
      expect(() => service.budget.budgetTransactions(owner, { date: "2025-02-02", page })).toThrow();
    expect(() => service.budget.budgetTransactions(owner, { date: "invalid" })).toThrow();
  });
  it("excludes actual active subscription payments across periods without changing total spending", () => {
    payment("Sample subscription", "2025-01-01");
    payment("Sample subscription", "2025-02-01", -1500);
    const shop = payment("Sample shop", "2025-02-02", -700);
    payment("Sample future shop", "2025-02-03", -800);
    payment("Sample transfer", "2025-02-02", -2000, true);
    payment("Sample income", "2025-02-02", 3000);
    for (const period of ["month", "year", "all"]) {
      expect(service.budget.dashboard(owner, period, "2025-02-02").budget).toEqual({
        month: "2025-02",
        limitCents: 5000,
        spendingCents: 700,
        remainingCents: 4300,
      });
    }
    const details = service.budget.budgetTransactions(owner, { date: "2025-02-02" });
    expect(details.total).toBe(1);
    expect(details.entries.map((entry) => entry.id)).toEqual([shop.id]);
    expect(details.entries.reduce((sum, entry) => sum - entry.amountCents, 0)).toBe(
      service.budget.dashboard(owner, "all", "2025-02-02").budget!.spendingCents,
    );
    expect(service.budget.budgetTransactions(other, { date: "2025-02-02" }).total).toBe(0);
    expect(service.budget.dashboard(owner, "month", "2025-02-02").activity.spendingCents).toBe(2200);
    expect(service.budget.dashboard(owner, "month", "2025-03-01").budget?.remainingCents).toBe(5000);
    expect(service.budget.dashboard(owner, "month", "2025-01-01").budget?.spendingCents).toBe(1000);
    expect(service.budget.dashboard(other, "month", "2025-02-02").budget).toBeNull();
  });

  it("excludes full annual payments and respects manual subscription exclusions", () => {
    const annual = payment("Sample annual", "2025-02-01", -12000);
    service.subscriptions.addSubscription(owner, { transactionId: annual.id, cadence: "yearly" });
    payment("Sample shop", "2025-02-02", -600);
    expect(service.subscriptions.list(owner, "2025-02-02").monthlyCents).toBe(1000);
    expect(service.budget.dashboard(owner, "month", "2025-02-02").budget?.remainingCents).toBe(4400);
    expect(service.budget.budgetTransactions(owner, { date: "2025-02-02" }).total).toBe(1);
    service.subscriptions.excludeSubscription(owner, { id: service.subscriptions.list(owner).entries[0].id });
    expect(service.budget.dashboard(owner, "month", "2025-02-02").budget?.remainingCents).toBe(-7600);
    expect(service.budget.budgetTransactions(owner, { date: "2025-02-02" }).total).toBe(2);
  });

  it("excludes all merged sources and uses activity at the selected date", () => {
    const first = payment("Sample first", "2025-02-01", -900);
    const second = payment("Sample replacement", "2025-02-02", -1100);
    service.subscriptions.addSubscription(owner, { transactionId: first.id, cadence: "monthly" });
    service.subscriptions.addSubscription(owner, { transactionId: second.id, cadence: "monthly" });
    const entries = service.subscriptions.list(owner).entries;
    service.subscriptions.mergeSubscriptions(owner, { id: entries[0].id, targetId: entries[1].id });
    service.subscriptions.renameSubscription(owner, { id: entries[1].id, name: "Sample merged" });
    expect(service.subscriptions.list(owner, "2025-02-02").monthlyCents).toBe(1100);
    expect(service.budget.budgetTransactions(owner, { date: "2025-02-02" }).total).toBe(0);
    expect(service.budget.dashboard(owner, "month", "2025-02-02").budget?.remainingCents).toBe(5000);
    expect(service.budget.dashboard(owner, "month", "2025-02-28").budget?.remainingCents).toBe(5000);
    expect(service.budget.dashboard(owner, "month", "2025-04-01").budget?.remainingCents).toBe(5000);
  });
});

describe("Custom dashboard period", () => {
  it("reports activity and history for an arbitrary date range", () => {
    payment("Sample before", "2025-01-31", -400);
    payment("Sample start", "2025-02-10", -700);
    payment("Sample income", "2025-03-05", 3000);
    payment("Sample end", "2025-03-15", -900);
    payment("Sample after", "2025-03-16", -1100);
    const report = service.budget.dashboard(owner, "custom", "2025-03-15", "2025-02-10");
    expect(report.startDate).toBe("2025-02-10");
    expect(report.endDate).toBe("2025-03-15");
    expect(report.history[0].date).toBe("2025-02-10");
    expect(report.history.at(-1)?.date).toBe("2025-03-15");
    expect(report.start.date).toBe("2025-02-09");
    expect(report.activity.spendingCents).toBe(1600);
    expect(report.activity.incomeCents).toBe(3000);
    const week = service.budget.dashboard(owner, "custom", "2025-02-19", "2025-02-13");
    expect(week.history.map((point) => point.date)).toEqual([
      "2025-02-13",
      "2025-02-14",
      "2025-02-15",
      "2025-02-16",
      "2025-02-17",
      "2025-02-18",
      "2025-02-19",
    ]);
    expect(week.history).toHaveLength(FINANCE_CUSTOM_PERIOD_MIN_DAYS);
  });

  it("rejects custom ranges shorter than the minimum number of days, counted inclusively", () => {
    for (const [start, end] of [
      ["2025-02-10", "2025-02-10"],
      ["2025-02-10", "2025-02-15"],
      ["2025-02-26", "2025-03-03"],
    ])
      expect(() => service.budget.dashboard(owner, "custom", end, start)).toThrow("finance.customPeriodTooShort");
    expect(service.budget.dashboard(owner, "custom", "2025-03-04", "2025-02-26").history).toHaveLength(7);
    expect(service.budget.dashboard(owner, "month", "2025-03-01").history).toHaveLength(1);
  });

  it("rejects missing, reversed or future custom ranges", () => {
    expect(() => service.budget.dashboard(owner, "custom", "2025-03-15")).toThrow("finance.invalidPeriod");
    expect(() => service.budget.dashboard(owner, "custom", "2025-03-15", "2025-03-16")).toThrow(
      "finance.invalidPeriod",
    );
    expect(() => service.budget.dashboard(owner, "custom", "2025-03-15", "invalid")).toThrow("finance.invalidDate");
    expect(() => service.budget.dashboard(owner, "custom", "2999-01-02", "2999-01-01")).toThrow("finance.futureDate");
  });
});
