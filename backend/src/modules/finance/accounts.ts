import { FINANCE_ACCOUNT_NAME_MAX_LENGTH, isFinanceAccountColor, isFinanceAccountIcon } from "../../shared/finance";
import { and, eq, asc } from "drizzle-orm";
import db from "../../db/client";
import {
  financeAccounts as accounts,
  financeObservations as observations,
  financeSettings as settings,
} from "../../db/schema/finance";
import { NotFoundError, ValidationError } from "../../utils/errors";
import { requireId, requireObject } from "../../utils/validation";
import { accountInput, today } from "./validation";
import type { FinanceAccount, FinanceData } from "../../types/finance";

type AccountRow = typeof accounts.$inferSelect;

export function presentAccount({ displayName, name, ...account }: AccountRow): FinanceAccount {
  return { ...account, name: displayName ?? name, originalName: name };
}

export class FinanceAccounts {
  account(userId: number, id: number) {
    const account = db
      .select()
      .from(accounts)
      .where(and(eq(accounts.userId, userId), eq(accounts.id, requireId(id))))
      .get();
    if (!account) throw new NotFoundError("finance.accountNotFound");
    return account;
  }
  data(userId: number): FinanceData {
    return {
      monthlyBudgetCents:
        db.select().from(settings).where(eq(settings.userId, userId)).get()?.monthlyBudgetCents ?? null,
      accounts: db
        .select()
        .from(accounts)
        .where(eq(accounts.userId, userId))
        .orderBy(asc(accounts.id))
        .all()
        .map(presentAccount),
      observations: db
        .select({
          id: observations.id,
          accountId: observations.accountId,
          date: observations.date,
          balanceCents: observations.balanceCents,
        })
        .from(observations)
        .innerJoin(accounts, eq(accounts.id, observations.accountId))
        .where(eq(accounts.userId, userId))
        .orderBy(asc(observations.date))
        .all(),
      today: today(),
    };
  }
  history(userId: number, id: number) {
    this.account(userId, id);
    return db.select().from(observations).where(eq(observations.accountId, id)).orderBy(asc(observations.date)).all();
  }
  createAccount(userId: number, input: unknown): FinanceAccount {
    const { openingBalanceCents, ...data } = accountInput(input);
    return db.transaction((tx) => {
      if (tx.select().from(accounts).where(eq(accounts.userId, userId)).all().length >= 200)
        throw new ValidationError("finance.accountLimit");
      const account = tx
        .insert(accounts)
        .values({ ...data, userId })
        .returning()
        .get();
      tx.insert(observations)
        .values({
          accountId: account.id,
          date: data.openingDate,
          balanceCents: openingBalanceCents,
        })
        .run();
      return presentAccount(account);
    });
  }
  setAppearance(userId: number, id: number, input: unknown): FinanceAccount {
    const account = this.account(userId, id);
    const { name, icon, color } = requireObject(input);
    if (name !== null && typeof name !== "string") throw new ValidationError("finance.invalidAccountName");
    const displayName = name?.trim() || null;
    if (displayName && displayName.length > FINANCE_ACCOUNT_NAME_MAX_LENGTH)
      throw new ValidationError("finance.invalidAccountName");
    if (icon !== null && !isFinanceAccountIcon(icon)) throw new ValidationError("finance.invalidIcon");
    if (color !== null && !isFinanceAccountColor(color)) throw new ValidationError("finance.invalidColor");
    return presentAccount(
      db
        .update(accounts)
        .set({ displayName: displayName === account.name ? null : displayName, icon, color })
        .where(and(eq(accounts.userId, userId), eq(accounts.id, account.id)))
        .returning()
        .get(),
    );
  }
}
