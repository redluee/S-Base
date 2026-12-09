import { beforeAll, beforeEach } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import {
  financeAccounts,
  financeSubscriptionPreferences,
  financeTransactions,
  modules,
  sessions,
  usermodulepermissions,
  users,
} from "../../db/schema";
import { app } from "../../index";
import { setupTestDb } from "../../test-utils";
import { FinanceService } from "./index";
import { today } from "./validation";

export function month(offset: number) {
  const date = new Date(`${today().slice(0, 7)}-01T00:00:00Z`);
  date.setUTCMonth(date.getUTCMonth() + offset);
  return date.toISOString().slice(0, 10);
}

export function useSubscriptionFixture(prefix: string) {
  const service = new FinanceService();
  const ids = { owner: 0, other: 0, forbidden: 0 };
  function addSubscription(userId: number, name: string, amountCents = -1000, offset = 0) {
    const account = service.accounts.createAccount(userId, {
      name: "Sample account",
      type: "current",
      openingDate: "2020-01-01",
      openingBalanceCents: 100000,
    });
    for (const date of [month(offset - 1), month(offset)]) {
      db.insert(financeTransactions)
        .values({
          accountId: account.id,
          fingerprint: `${account.id}-${date}`,
          date,
          amountCents,
          name,
          description: "Sample payment",
        })
        .run();
    }
    return service.subscriptions.list(userId).entries.find((entry) => entry.accountId === account.id)!;
  }
  async function http(userId: number | null, path: string, method: string, body?: unknown) {
    return app.handle(
      new Request(`http://localhost/api/finance${path}`, {
        method,
        headers: {
          "Content-Type": "application/json",
          ...(userId ? { Cookie: `session_id=${prefix}-${userId}` } : {}),
        },
        ...(body === undefined ? {} : { body: JSON.stringify(body) }),
      }),
    );
  }
  beforeAll(async () => {
    await setupTestDb();
    const mod = db.select().from(modules).where(eq(modules.moduleName, "finance")).get()!;
    const created: number[] = [];
    for (const [index, role] of ["owner", "other", "forbidden"].entries()) {
      const user = db
        .insert(users)
        .values({ username: `${prefix}-${role}`, pswdHash: "unused" })
        .returning()
        .get();
      created.push(user.userId);
      if (index < 2) db.insert(usermodulepermissions).values({ userId: user.userId, moduleId: mod.moduleId }).run();
      db.insert(sessions)
        .values({ sessionId: `${prefix}-${user.userId}`, userId: user.userId, expiresAt: "2099-01-01T00:00:00.000Z" })
        .run();
    }
    [ids.owner, ids.other, ids.forbidden] = created;
  });
  beforeEach(() => {
    for (const userId of [ids.owner, ids.other]) {
      db.delete(financeSubscriptionPreferences).where(eq(financeSubscriptionPreferences.userId, userId)).run();
      db.delete(financeAccounts).where(eq(financeAccounts.userId, userId)).run();
    }
  });
  return { service, ids, addSubscription, http };
}
