import { createHash } from "node:crypto";
import { and, asc, count, desc, eq, gte, lte } from "drizzle-orm";
import db from "../../db/client";
import {
  financeAccounts as accounts,
  financeGoals as goals,
  financeImportSources as sources,
  financeTransactions as transactions,
  financeSettings as settings,
  financeSubscriptionPreferences as subscriptionPreferences,
} from "../../db/schema/finance";
import { calendarDate, periodRange, today } from "./validation";
import { ValidationError } from "../../utils/errors";
import { requireObject } from "../../utils/validation";
import { savingsTransferAccount } from "./transfer-detection";
import { inferredBalances } from "./inferred-balances";
import { FINANCE_TRANSACTION_PAGE_SIZE_MAX } from "../../shared/finance";
import type { FinanceActivity, FinanceData } from "../../types/finance";

export function importKey(userId: number, value: unknown) {
  return createHash("sha256")
    .update(JSON.stringify([userId, value]))
    .digest("hex");
}

export function accountNumberKey(userId: number, value: string) {
  const normalized = value.replace(/\s/g, "").toUpperCase();
  const dutch = /^NL\d{2}INGB(\d{10})$/.exec(normalized);
  return importKey(
    userId,
    dutch ? dutch[1] : /^\d{1,10}$/.test(normalized) ? normalized.padStart(10, "0") : normalized,
  );
}

const transactionColumns = {
  id: transactions.id,
  accountId: transactions.accountId,
  date: transactions.date,
  amountCents: transactions.amountCents,
  name: transactions.name,
  description: transactions.description,
  counterpartyKey: transactions.counterpartyKey,
  counterparty: transactions.counterparty,
  transferOverride: transactions.transferOverride,
  method: transactions.method,
};

type TransactionRow = Pick<typeof transactions.$inferSelect, keyof typeof transactionColumns>;

export class FinanceTransactions {
  private transferAnnotator(userId: number) {
    const accountsByNumber = new Map<string, number[]>();
    for (const source of db.select().from(sources).where(eq(sources.userId, userId)).all())
      accountsByNumber.set(source.numberKey, [...(accountsByNumber.get(source.numberKey) ?? []), source.accountId]);
    return ({ counterpartyKey, transferOverride, method, ...entry }: TransactionRow) => {
      const savingsNumber =
        savingsTransferAccount(entry.description, entry.amountCents)?.replace(/[- ]/g, "").toUpperCase() ?? null;
      const automaticTransfer =
        (counterpartyKey !== null && accountsByNumber.has(counterpartyKey)) || savingsNumber !== null;
      const possibleKeys = savingsNumber
        ? [savingsNumber, `${savingsNumber.slice(0, 4)}-${savingsNumber.slice(4)}`].map((number) =>
            accountNumberKey(userId, number),
          )
        : [];
      const counterparties = [...new Set([counterpartyKey, ...possibleKeys])].flatMap((key) =>
        key === null ? [] : (accountsByNumber.get(key) ?? []),
      );
      const counterpartyAccountId = counterparties.length === 1 ? counterparties[0] : undefined;
      return {
        ...entry,
        method: method ?? undefined,
        internalTransfer: transferOverride ?? automaticTransfer,
        automaticTransfer,
        counterpartyAccountId,
        counterpartyIdentity: possibleKeys[0] ?? counterpartyKey ?? "unidentified",
        savings: savingsNumber !== null,
      };
    };
  }
  private transactionRows(userId: number, start: string, end: string, limit?: { offset: number; count: number }) {
    const query = db
      .select(transactionColumns)
      .from(transactions)
      .innerJoin(accounts, eq(accounts.id, transactions.accountId))
      .where(and(eq(accounts.userId, userId), gte(transactions.date, start), lte(transactions.date, end)))
      .orderBy(desc(transactions.date), desc(transactions.id));
    return limit ? query.limit(limit.count).offset(limit.offset).all() : query.all();
  }
  private transactionCount(userId: number, start: string, end: string) {
    return (
      db
        .select({ total: count() })
        .from(transactions)
        .innerJoin(accounts, eq(accounts.id, transactions.accountId))
        .where(and(eq(accounts.userId, userId), gte(transactions.date, start), lte(transactions.date, end)))
        .get()?.total ?? 0
    );
  }
  private transferEntries(userId: number, start: string, end: string) {
    return this.transactionRows(userId, start, end).map(this.transferAnnotator(userId));
  }
  periodTransactions(userId: number, start: string, end: string) {
    return this.transferEntries(userId, start, end).map(
      ({ counterpartyAccountId, counterpartyIdentity, savings, counterparty, ...entry }) => entry,
    );
  }
  counterpartyTransactions(userId: number, start: string, end: string) {
    return this.transferEntries(userId, start, end).map(
      ({ counterpartyAccountId, savings, automaticTransfer, ...entry }) => entry,
    );
  }
  dashboardBalances(userId: number, data: FinanceData) {
    const transfers = this.transferEntries(userId, "1900-01-01", "9999-12-31").filter(
      (entry) => entry.internalTransfer,
    );
    return inferredBalances(data, transfers);
  }
  activity(userId: number, start: string, end: string): FinanceActivity {
    const entries = this.periodTransactions(userId, start, end);
    let incomeCents = 0,
      spendingCents = 0,
      excludedCount = 0;
    const perAccount = new Map<number, { accountId: number; incomeCents: number; spendingCents: number }>();
    for (const entry of entries) {
      if (entry.internalTransfer) {
        excludedCount++;
        continue;
      }
      const account = perAccount.get(entry.accountId) ?? {
        accountId: entry.accountId,
        incomeCents: 0,
        spendingCents: 0,
      };
      perAccount.set(entry.accountId, account);
      if (entry.amountCents > 0) {
        incomeCents += entry.amountCents;
        account.incomeCents += entry.amountCents;
      } else {
        spendingCents -= entry.amountCents;
        account.spendingCents -= entry.amountCents;
      }
    }
    const coverage = db
      .select({ accountId: transactions.accountId, date: transactions.date })
      .from(transactions)
      .innerJoin(accounts, eq(accounts.id, transactions.accountId))
      .where(eq(accounts.userId, userId))
      .orderBy(asc(transactions.date))
      .all();
    const coverageByAccount = new Map<number, { accountId: number; firstDate: string; lastDate: string }>();
    for (const entry of coverage) {
      const previous = coverageByAccount.get(entry.accountId);
      coverageByAccount.set(entry.accountId, {
        accountId: entry.accountId,
        firstDate: previous?.firstDate ?? entry.date,
        lastDate: entry.date,
      });
    }
    return {
      incomeCents,
      spendingCents,
      netCents: incomeCents - spendingCents,
      transactionCount: entries.length,
      excludedCount,
      coverage: [...coverageByAccount.values()],
      accounts: [...perAccount.values()],
    };
  }
  transactionList(userId: number, input: Record<string, unknown>) {
    const start = calendarDate(input.start ?? "1900-01-01"),
      end = calendarDate(input.end ?? today());
    const page = Number(input.page ?? 1);
    const pageSize = Number(input.pageSize ?? 50);
    if (
      start > end ||
      !Number.isInteger(page) ||
      page < 1 ||
      page > 100000 ||
      !Number.isInteger(pageSize) ||
      pageSize < 1 ||
      pageSize > FINANCE_TRANSACTION_PAGE_SIZE_MAX
    )
      throw new ValidationError("finance.transactions.invalidFilter");
    periodRange(input.period, start, end);
    const query = typeof input.search === "string" ? input.search.trim().toLowerCase() : "";
    const candidates = input.subscriptionCandidate === "true";
    const offset = (page - 1) * pageSize;
    const annotate = this.transferAnnotator(userId);
    const present = ({
      counterpartyAccountId,
      counterpartyIdentity,
      savings,
      counterparty,
      ...entry
    }: ReturnType<typeof annotate>) =>
      entry.internalTransfer && counterpartyAccountId !== undefined ? { ...entry, counterpartyAccountId } : entry;
    if (!query && !candidates)
      return {
        entries: this.transactionRows(userId, start, end, { offset, count: pageSize }).map((row) =>
          present(annotate(row)),
        ),
        total: this.transactionCount(userId, start, end),
        page,
        pageSize,
      };
    const matches = this.transactionRows(userId, start, end).filter(
      (row) =>
        (!candidates || (row.amountCents < 0 && row.name.trim())) &&
        (!query || `${row.name} ${row.description}`.toLowerCase().includes(query)),
    );
    const entries = candidates
      ? matches.map(annotate).filter((entry) => !entry.internalTransfer)
      : matches.slice(offset, offset + pageSize).map(annotate);
    return {
      entries: (candidates ? entries.slice(offset, offset + pageSize) : entries).map(present),
      total: candidates ? entries.length : matches.length,
      page,
      pageSize,
    };
  }
  resetFinance(userId: number, input: unknown) {
    if (requireObject(input).confirmation !== "DELETE_FINANCE")
      throw new ValidationError("finance.settings.confirmRequired");
    return db.transaction((tx) => {
      tx.delete(subscriptionPreferences).where(eq(subscriptionPreferences.userId, userId)).run();
      tx.delete(settings).where(eq(settings.userId, userId)).run();
      tx.delete(goals).where(eq(goals.userId, userId)).run();
      tx.delete(accounts).where(eq(accounts.userId, userId)).run();
      return { success: true };
    });
  }
}
