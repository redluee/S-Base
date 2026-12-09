import { financeAccountAppearance, financeAccountColors, financeAccountIcons } from "../../shared/finance";
import { beforeAll, beforeEach, describe, expect, it } from "bun:test";
import { and, eq } from "drizzle-orm";
import db from "../../db/client";
import { users, modules, usermodulepermissions, sessions } from "../../db/schema";
import { financeAccounts, financeObservations } from "../../db/schema/finance";
import { setupTestDb } from "../../test-utils";
import { FinanceService } from "./index";
import { NotFoundError, ValidationError } from "../../utils/errors";
import { calendarDate, cents } from "./validation";
import { app } from "../../index";

import type { FinanceDashboard } from "../../types/finance";

const service = new FinanceService();
let owner: number, other: number, moduleId: number;
const accountInput = (type = "current", amount = 10000, date = "2025-01-01") => ({
  name: "Sample account",
  type,
  openingDate: date,
  openingBalanceCents: amount,
});
const create = (type = "current", amount = 10000, date = "2025-01-01") =>
  service.accounts.createAccount(owner, accountInput(type, amount, date));
const balance = (accountId: number, date: string, balanceCents: number) =>
  db
    .insert(financeObservations)
    .values({ accountId, date, balanceCents })
    .onConflictDoUpdate({
      target: [financeObservations.accountId, financeObservations.date],
      set: { balanceCents },
    })
    .run();
const removeBalance = (accountId: number, date: string) =>
  db
    .delete(financeObservations)
    .where(and(eq(financeObservations.accountId, accountId), eq(financeObservations.date, date)))
    .run();
const setArchived = (accountId: number, archived: boolean) =>
  db.update(financeAccounts).set({ archived }).where(eq(financeAccounts.id, accountId)).run();

beforeAll(async () => {
  await setupTestDb();
  owner = db.insert(users).values({ username: "finance-owner-test", pswdHash: "unused" }).returning().get().userId;
  other = db.insert(users).values({ username: "finance-other-test", pswdHash: "unused" }).returning().get().userId;
  moduleId = db.select().from(modules).where(eq(modules.moduleName, "finance")).get()!.moduleId;
  for (const userId of [owner, other]) {
    db.insert(usermodulepermissions).values({ userId, moduleId }).run();
    db.insert(sessions)
      .values({
        sessionId: `finance-test-${userId}`,
        userId,
        expiresAt: "2099-01-01T00:00:00.000Z",
      })
      .run();
  }
});
beforeEach(() => {
  db.delete(financeAccounts).where(eq(financeAccounts.userId, owner)).run();
});

describe("Finance validation and exact amounts", () => {
  it("accepts signed integer cents and rejects floats, unsafe values, strings and invalid dates", () => {
    expect(cents(101)).toBe(101);
    expect(cents(-101)).toBe(-101);
    for (const value of [1.1, NaN, Infinity, Number.MAX_SAFE_INTEGER, "100", null, true])
      expect(() => cents(value)).toThrow();
    for (const value of ["2025-02-29", "2025-04-31", "2025-1-01", "2025-01-01T00:00:00Z", "2099-01-01"])
      expect(() => calendarDate(value)).toThrow();
    expect(calendarDate("2024-02-29")).toBe("2024-02-29");
    expect(calendarDate("2099-01-01", true)).toBe("2099-01-01");
    expect(() => create("investment")).toThrow();
    expect(() => create("current", 0.1)).toThrow();
    expect(() => service.accounts.createAccount(owner, { ...accountInput(), name: " " })).toThrow();
  });
  it("adds cents exactly, supports historical dates and never backfills from future observations", () => {
    const a = create("current", 10),
      b = create("savings", 20);
    balance(a.id, "2025-02-01", 11);
    balance(b.id, "2025-02-01", 22);
    expect(service.budget.dashboard(owner, "year", "2025-02-01").end.totalCents).toBe(33);
    expect(service.budget.dashboard(owner, "year", "2025-01-15").end.totalCents).toBe(30);
    removeBalance(b.id, "2025-01-01");
    const report = service.budget.dashboard(owner, "year", "2025-01-15");
    expect(report.end.totalCents).toBe(10);
    expect(report.end.savingsCents).toBeNull();
    expect(report.end.complete).toBe(false);
    expect(report.end.accounts.find((x) => x.id === b.id)?.balanceCents).toBeNull();
    expect(report.comparison.reason).toBe("insufficient");
  });
});

describe("Historical observations and period comparisons", () => {
  it("uses calendar period boundaries, reports zero baselines and changed coverage", () => {
    const a = create("current", 0, "2024-12-31");
    balance(a.id, "2025-01-20", 123);
    const year = service.budget.dashboard(owner, "year", "2025-02-10");
    expect(year.comparison).toEqual({
      changeCents: 123,
      percent: null,
      reason: "zero",
    });
    const month = service.budget.dashboard(owner, "month", "2025-02-10");
    expect(month.startDate).toBe("2025-02-01");
    expect(month.start.totalCents).toBe(123);
    expect(month.comparison.reason).toBe("insufficient");
    balance(a.id, "2025-02-05", 123);
    expect(service.budget.dashboard(owner, "month", "2025-02-10").comparison.percent).toBe(0);
    expect(service.budget.dashboard(owner, "month", "2025-02-01").comparison.reason).toBe("insufficient");
    create("savings", 100, "2025-02-05");
    expect(service.budget.dashboard(owner, "month", "2025-02-10").comparison.reason).toBe("cohort");
    expect(service.budget.dashboard(owner, "all", "2024-01-01").end.totalCents).toBeNull();
  });
  it("calculates absolute and percentage change without rounding cents", () => {
    const a = create("current", 10001, "2024-12-31");
    balance(a.id, "2025-02-01", 11002);
    const { comparison } = service.budget.dashboard(owner, "year", "2025-03-01");
    expect(comparison.changeCents).toBe(1001);
    expect(comparison.percent).toBeCloseTo((1001 / 10001) * 100, 10);
  });
  it("recalculates past edits and keeps archived balances in current and historical totals", () => {
    const a = create();
    balance(a.id, "2025-02-01", 15000);
    balance(a.id, "2025-01-01", 5000);
    expect(service.budget.dashboard(owner, "all", "2025-03-01").comparison.changeCents).toBe(10000);
    setArchived(a.id, true);
    expect(service.budget.dashboard(owner, "year", "2025-03-01").end.totalCents).toBe(15000);
    expect(service.budget.dashboard(owner, "year", "2025-01-01").end.totalCents).toBe(5000);
    expect(service.accounts.history(owner, a.id)[0].balanceCents).toBe(5000);
  });
  it("counts transfers as no overall growth once both balances reflect them", () => {
    const a = create("current", 20000),
      b = create("savings", 10000);
    balance(a.id, "2025-02-01", 15000);
    expect(service.budget.dashboard(owner, "year", "2025-02-01").end.mixedDates).toBe(true);
    balance(b.id, "2025-02-01", 15000);
    const report = service.budget.dashboard(owner, "month", "2025-02-01");
    expect(report.comparison.changeCents).toBe(0);
    expect(report.savingsComparison.changeCents).toBe(5000);
    expect(report.end.mixedDates).toBe(false);
  });
});

async function request(userId: number | null, path: string, method = "GET", body?: unknown) {
  return app.handle(
    new Request(`http://localhost/api/finance${path}`, {
      method,
      headers: {
        "Content-Type": "application/json",
        ...(userId ? { Cookie: `session_id=finance-test-${userId}` } : {}),
      },
      ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
    }),
  );
}
describe("Finance API permissions and ownership", () => {
  it("denies unauthenticated and module-forbidden requests", async () => {
    expect((await request(null, "/")).status).toBe(401);
    db.delete(usermodulepermissions)
      .where(and(eq(usermodulepermissions.userId, other), eq(usermodulepermissions.moduleId, moduleId)))
      .run();
    try {
      for (const [path, method, body] of [
        ["/", "GET"],
        ["/dashboard", "GET"],
        ["/import/preview", "POST", { content: "x" }],
        ["/import", "POST", { content: "x", selections: [] }],
        ["/transactions", "GET"],
      ] as const)
        expect((await request(other, path, method, body)).status).toBe(403);
    } finally {
      db.insert(usermodulepermissions).values({ userId: other, moduleId }).run();
    }
  });
  it("denies cross-user history and hides other users' accounts and balances", async () => {
    const a = create("savings");
    expect(() => service.accounts.account(other, a.id)).toThrow(NotFoundError);
    const otherData = service.accounts.data(other);
    expect(otherData.accounts).toHaveLength(0);
    expect(otherData.observations).toHaveLength(0);
    const otherDashboard = (await (
      await request(other, "/dashboard?period=all&date=2025-03-01")
    ).json()) as FinanceDashboard;
    expect(otherDashboard.end.accounts).toHaveLength(0);
    const cases: [string, string, unknown?][] = [
      [`/accounts/${a.id}/history`, "GET"],
      [`/accounts/${a.id}`, "PUT", accountInput()],
      [`/accounts/${a.id}/archive`, "PUT", { archived: true }],
      [`/accounts/${a.id}/observations/2025-01-01`, "DELETE"],
      [
        "/balances",
        "POST",
        {
          date: "2025-01-01",
          entries: [{ accountId: a.id, balanceCents: 1, expectedCents: 10000 }],
        },
      ],
    ];
    for (const [path, method, body] of cases) expect((await request(other, path, method, body)).status).toBe(404);
  });
  it("rejects manual data edits and preserves data on rejected writes", async () => {
    const a = create("savings");
    const before = service.accounts.data(owner);
    const cases: [string, string, unknown?][] = [
      ["/accounts", "POST", accountInput()],
      [`/accounts/${a.id}`, "PUT", accountInput()],
      [`/accounts/${a.id}/archive`, "PUT", { archived: true }],
      [`/accounts/${a.id}/observations/2025-01-01`, "DELETE"],
      [
        "/balances",
        "POST",
        { date: "2025-01-01", entries: [{ accountId: a.id, balanceCents: 1, expectedCents: 10000 }] },
      ],
    ];
    for (const [path, method, body] of cases) {
      expect((await request(owner, path, method, body)).status).toBe(404);
      expect(service.accounts.data(owner)).toEqual(before);
    }
    expect((await request(owner, `/accounts/${a.id}/history`)).status).toBe(200);
    expect((await request(owner, "/dashboard?date=2025-02-30")).status).toBe(400);
    expect((await request(owner, "/")).headers.get("Cache-Control")).toBe("no-store");
  });
});

describe("Finance account appearance", () => {
  const appearance = (name: string | null, icon: unknown = null, color: unknown = null) => ({ name, icon, color });
  const put = (user: number | null, id: number, body: unknown) =>
    request(user, `/accounts/${id}/appearance`, "PUT", body);

  it("persists every shape and colour, clears them, and leaves balances and details unchanged", async () => {
    const account = create();
    const before = service.accounts.data(owner);
    expect(financeAccountIcons).toHaveLength(10);
    expect(financeAccountColors).toHaveLength(8);
    for (const icon of financeAccountIcons) {
      for (const color of financeAccountColors) {
        const response = await put(owner, account.id, { ...appearance(null, icon, color), openingBalanceCents: 0 });
        expect(response.status).toBe(200);
        expect(await response.json()).toMatchObject({ icon, color, name: "Sample account" });
      }
      expect(service.accounts.data(owner).accounts[0]?.icon).toBe(icon);
      expect(service.budget.dashboard(owner, "all", "2025-02-01").end.accounts[0]?.icon).toBe(icon);
    }
    expect((await put(owner, account.id, appearance(null))).status).toBe(200);
    expect(service.accounts.data(owner)).toEqual(before);
  });

  it("overrides the name everywhere while keeping the original, trimming and clearing it", () => {
    const account = create();
    const renamed = service.accounts.setAppearance(owner, account.id, appearance("  Daily spending  ", "card", "cyan"));
    expect(renamed).toMatchObject({
      name: "Daily spending",
      originalName: "Sample account",
      icon: "card",
      color: "cyan",
    });
    expect(service.accounts.data(owner).accounts[0]?.name).toBe("Daily spending");
    expect(service.budget.dashboard(owner, "all", "2025-02-01").end.accounts[0]?.name).toBe("Daily spending");
    expect(service.accounts.account(owner, account.id).name).toBe("Sample account");
    for (const name of ["   ", "", null, " Sample account "]) {
      service.accounts.setAppearance(owner, account.id, appearance("Other"));
      expect(service.accounts.setAppearance(owner, account.id, appearance(name)).name).toBe("Sample account");
      expect(service.accounts.account(owner, account.id).displayName).toBeNull();
    }
    expect(service.accounts.setAppearance(owner, account.id, appearance("x".repeat(30))).name).toBe("x".repeat(30));
  });

  it("returns created accounts in the same shape as listed accounts", () => {
    const account = create();
    expect(account).toEqual(service.accounts.data(owner).accounts[0]);
    expect(account).toMatchObject({ name: "Sample account", originalName: "Sample account" });
    expect(account).not.toHaveProperty("displayName");
  });

  it("rejects invalid names, shapes and colours without changing the account", () => {
    const account = create();
    service.accounts.setAppearance(owner, account.id, appearance("Kept", "coin", "lime"));
    const before = service.accounts.data(owner);
    const cases: [unknown, string][] = [
      [appearance("x".repeat(31)), "finance.invalidAccountName"],
      [{ ...appearance(null), name: 5 }, "finance.invalidAccountName"],
      [{ icon: null, color: null }, "finance.invalidAccountName"],
      [appearance(null, "piggy-bank"), "finance.invalidIcon"],
      [appearance(null, ""), "finance.invalidIcon"],
      [appearance(null, "toString"), "finance.invalidIcon"],
      [{ name: null, color: null }, "finance.invalidIcon"],
      [appearance(null, null, "#00E3A4"), "finance.invalidColor"],
      [appearance(null, null, "red"), "finance.invalidColor"],
      [appearance(null, null, "constructor"), "finance.invalidColor"],
      [{ name: null, icon: null }, "finance.invalidColor"],
    ];
    for (const [body, key] of cases) {
      const error = (() => {
        try {
          service.accounts.setAppearance(owner, account.id, body);
        } catch (caught) {
          return caught;
        }
      })();
      expect(error).toBeInstanceOf(ValidationError);
      expect((error as ValidationError).key).toBe(key);
    }
    expect(service.accounts.data(owner)).toEqual(before);
  });

  it("protects account ownership and module access", async () => {
    const account = create();
    for (const body of [appearance(null, "unknown"), appearance(null, null, "red"), appearance("x".repeat(31))])
      expect((await put(owner, account.id, body)).status).toBe(400);
    expect((await put(other, account.id, appearance("Taken", "wallet"))).status).toBe(404);
    expect(() => service.accounts.setAppearance(other, account.id, appearance("Taken"))).toThrow(NotFoundError);
    expect((await put(null, account.id, appearance("Taken", "wallet"))).status).toBe(401);
    db.delete(usermodulepermissions)
      .where(and(eq(usermodulepermissions.userId, owner), eq(usermodulepermissions.moduleId, moduleId)))
      .run();
    try {
      expect((await put(owner, account.id, appearance("Taken", "wallet"))).status).toBe(403);
    } finally {
      db.insert(usermodulepermissions).values({ userId: owner, moduleId }).run();
    }
    expect(service.accounts.data(owner).accounts[0]).toMatchObject({ name: "Sample account", icon: null, color: null });
  });

  it("falls back to a shape and colour per account type", () => {
    expect(financeAccountAppearance({ type: "current" })).toEqual({ icon: "wallet", color: "green" });
    expect(financeAccountAppearance({ type: "savings" })).toEqual({ icon: "piggy", color: "violet" });
    expect(financeAccountAppearance({ type: "untracked" })).toEqual({ icon: "card", color: "blue" });
    expect(financeAccountAppearance({ type: "savings", icon: "house", color: null })).toEqual({
      icon: "house",
      color: "violet",
    });
  });
});
