"use client";

import { useEffect, useRef, useState } from "react";
import type { FinanceAccount } from "@backend/types/finance";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import { formatCount, formatDayMonthYear, formatMoney } from "./lib/finance-format";
import { loadLatestPayments, loadOlderPayments, type PaymentHistory } from "./lib/finance-subscriptions";
import { Action } from "./ui";

/**
 * Full payment history of one subscription, newest first, loaded page by page from the newest end.
 * Render with a key of the subscription id, payment count and last date so a different subscription or new
 * payments start from a clean state.
 */
export function SubscriptionPayments({
  subscriptionId,
  paymentCount,
  totalCents,
  merged,
  accounts,
}: {
  subscriptionId: string;
  paymentCount: number;
  totalCents: number;
  merged: boolean;
  accounts: FinanceAccount[];
}) {
  const [history, setHistory] = useState<PaymentHistory | null>(null);
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const request = useRef(0);

  useEffect(() => {
    const token = ++request.current;
    loadLatestPayments((page) => financeApi.subscriptionTransactions(subscriptionId, page), paymentCount).then(
      (value) => {
        if (request.current !== token) return;
        setHistory(value);
        setLoading(false);
      },
      () => {
        if (request.current !== token) return;
        setFailed(true);
        setLoading(false);
      },
    );
  }, [subscriptionId, paymentCount, attempt]);

  useEffect(
    () => () => {
      request.current++;
    },
    [],
  );

  function loadMore() {
    if (!history || loading) return;
    const token = ++request.current;
    setLoading(true);
    setFailed(false);
    loadOlderPayments((page) => financeApi.subscriptionTransactions(subscriptionId, page), history).then(
      (value) => {
        if (request.current !== token) return;
        setHistory(value);
        setLoading(false);
      },
      () => {
        if (request.current !== token) return;
        setFailed(true);
        setLoading(false);
      },
    );
  }

  function retry() {
    if (history) return loadMore();
    setLoading(true);
    setFailed(false);
    setAttempt((value) => value + 1);
  }

  const rows = history?.rows ?? [];
  const accountName = (id: number) => accounts.find((account) => account.id === id)?.name;

  return (
    <div className="flex flex-col gap-2">
      <span className="fin-eyebrow-sm text-fin-muted">
        {paymentCount > 0
          ? t("finance.subs.paymentsTitle", { count: formatCount(paymentCount), total: formatMoney(totalCents) })
          : t("finance.subs.payments")}
      </span>
      {history && rows.length === 0 && <p className="text-sm text-fin-muted">{t("finance.subs.noPayments")}</p>}
      {rows.length > 0 && (
        <ul className="flex flex-col gap-0.5 overflow-hidden rounded-fin-tile">
          {rows.map((payment) => (
            <li key={payment.id} className="flex items-center justify-between gap-3 bg-fin-inset px-3.5 py-[11px] text-sm">
              <span className="shrink-0 text-fin-soft">{formatDayMonthYear(payment.date)}</span>
              <span className="min-w-0 flex-1 truncate text-right text-fin-muted">
                {merged ? payment.name : accountName(payment.accountId)}
              </span>
              <span className="fin-num shrink-0 text-fin-fg">{formatMoney(payment.amountCents)}</span>
            </li>
          ))}
        </ul>
      )}
      {loading && (
        <p role="status" className="text-sm text-fin-muted">
          {t("finance.loading")}
        </p>
      )}
      {failed && !loading && (
        <div role="alert" className="flex flex-wrap items-center gap-2">
          <span className="text-sm text-fin-danger">{t("finance.subs.paymentsFailed")}</span>
          <Action size="sm" variant="secondary" onClick={retry}>
            {t("finance.retry")}
          </Action>
        </div>
      )}
      {history && history.page > 1 && !loading && !failed && (
        <Action size="sm" variant="secondary" className="self-start" onClick={loadMore}>
          {t("finance.subs.loadMore")}
        </Action>
      )}
    </div>
  );
}
