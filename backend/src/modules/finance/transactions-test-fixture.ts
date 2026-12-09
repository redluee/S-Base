import { beforeAll, beforeEach } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { financeAccounts, financeTransactions, modules, sessions, usermodulepermissions, users } from "../../db/schema";
import { financeSettings } from "../../db/schema/finance";
import { app } from "../../index";
import { setupTestDb } from "../../test-utils";
import type { FinanceImportSelection } from "../../types/finance";
import { FinanceService } from "./index";

export const csv = [
  "Datum;Naam / Omschrijving;Rekening;Tegenrekening;Af Bij;Bedrag (EUR);Mededelingen;Saldo na mutatie",
  "20250101;Sample income;DEMO0001;EXTERNAL0001;Bij;100,00;Sample salary;100,00",
  "20250102;Sample savings;DEMO0001;DEMO0002;Af;20,00;Sample transfer;80,00",
  "20250103;Sample shop;DEMO0001;EXTERNAL0002;Af;10,00;Sample purchase;70,00",
  "20250102;Sample current;DEMO0002;DEMO0001;Bij;20,00;Sample transfer;520,00",
].join("\n");

export function overrideTransfer(id: number, transferOverride: boolean | null) {
  db.update(financeTransactions).set({ transferOverride }).where(eq(financeTransactions.id, id)).run();
}

export function useTransactionsFixture(prefix: string) {
  const service = new FinanceService();
  const ids = { owner: 0, other: 0, forbidden: 0 };
  function selections(): FinanceImportSelection[] {
    return service.imports
      .previewImport(ids.owner, { content: csv, order: "ascending" })
      .sources.map((source, index) => ({
        sourceKey: source.sourceKey,
        newAccount: { name: `Sample account ${index}`, type: index ? "savings" : "current" },
        extendOpening: false,
        entries: source.balances.map((balance) => ({ date: balance.date, expectedCents: null })),
      }));
  }
  function initial(userId = ids.owner) {
    return service.imports.importBalances(userId, { content: csv, order: "ascending", selections: selections() });
  }
  async function http(userId: number | null, path: string, method = "GET", body?: unknown) {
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
      db.delete(financeSettings).where(eq(financeSettings.userId, userId)).run();
      db.delete(financeAccounts).where(eq(financeAccounts.userId, userId)).run();
    }
  });
  return { service, ids, selections, initial, http };
}
