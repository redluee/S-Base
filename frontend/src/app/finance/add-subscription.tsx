"use client";

import { useEffect, useState, type FormEvent } from "react";
import type { FinanceData, FinanceSubscriptionCadence, FinanceTransaction, FinanceTransactionPage } from "@backend/types/finance";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import { formatCount, formatDayMonthYear, formatMoney } from "./lib/finance-format";
import { subscriptionCadences } from "./lib/finance-subscriptions";
import { Sheet } from "./sheet";
import { ShapeIcon } from "./shapes";
import { Action, Notice, cx, errorText, fieldLabelClass, inputClass, Select } from "./ui";

/** Bottom sheet: pick a debit transaction and a cadence; its payee becomes a subscription. */
export function AddSubscriptionSheet({
  open,
  data,
  onClose,
  onAdded,
}: {
  open: boolean;
  data: FinanceData;
  onClose: () => void;
  onAdded: (name: string) => Promise<void>;
}) {
  return (
    <Sheet
      open={open}
      onClose={onClose}
      title={t("finance.subs.addTitle")}
      caption={t("finance.subs.addCaption")}
      icon={<ShapeIcon shape="ring" className="size-7 text-fin-accent" />}
    >
      {open && <AddSubscriptionForm data={data} onClose={onClose} onAdded={onAdded} />}
    </Sheet>
  );
}

function AddSubscriptionForm({
  data,
  onClose,
  onAdded,
}: {
  data: FinanceData;
  onClose: () => void;
  onAdded: (name: string) => Promise<void>;
}) {
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(1);
  const [result, setResult] = useState<FinanceTransactionPage | null>(null);
  const [selected, setSelected] = useState<FinanceTransaction | null>(null);
  const [cadence, setCadence] = useState<FinanceSubscriptionCadence>("monthly");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    let active = true;
    const timer = setTimeout(() => {
      financeApi
        .subscriptionCandidates(search, page)
        .then((value) => {
          if (!active) return;
          setResult(value);
          setLoading(false);
        })
        .catch((err: unknown) => {
          if (!active) return;
          setError(errorText(err));
          setLoading(false);
        });
    }, 200);
    return () => {
      active = false;
      clearTimeout(timer);
    };
  }, [search, page, retry]);

  function changePage(value: number) {
    setPage(value);
    setLoading(true);
    setError("");
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!selected || busy) return;
    setBusy(true);
    setError("");
    try {
      await financeApi.addSubscription(selected.id, cadence);
      await onAdded(selected.name);
      onClose();
    } catch (err) {
      setError(errorText(err));
    } finally {
      setBusy(false);
    }
  }

  const pages = result ? Math.max(1, Math.ceil(result.total / result.pageSize)) : 1;
  const accountName = (id: number) => data.accounts.find((account) => account.id === id)?.name ?? "";

  return (
    <form onSubmit={submit} aria-busy={busy} className="flex flex-col gap-3.5">
      <p className="text-fin-body text-fin-soft">{t("finance.subscriptions.addHelp")}</p>
      <label className={fieldLabelClass}>
        {t("finance.subscriptions.search")}
        <input
          type="search"
          className={inputClass}
          value={search}
          disabled={busy}
          onChange={(event) => {
            setSearch(event.target.value);
            changePage(1);
          }}
        />
      </label>

      <fieldset disabled={busy} className="flex min-w-0 flex-col gap-2">
        <legend className="fin-eyebrow-sm mb-1.5 text-fin-muted">{t("finance.subscriptions.selectTransaction")}</legend>
        {loading ? (
          <p role="status" className="py-4 text-sm text-fin-muted">
            {t("finance.loading")}
          </p>
        ) : result && result.entries.length > 0 ? (
          <ul className="flex flex-col gap-0.5 overflow-hidden rounded-fin-tile">
            {result.entries.map((entry) => {
              const checked = selected?.id === entry.id;
              return (
                <li key={entry.id}>
                  <label
                    className={cx(
                      "flex min-h-11 cursor-pointer items-center gap-3 bg-fin-inset px-3.5 py-3 transition-colors duration-200",
                      checked && "bg-fin-raised",
                    )}
                  >
                    <input
                      type="radio"
                      name="transaction"
                      className="peer sr-only"
                      checked={checked}
                      onChange={() => setSelected(entry)}
                    />
                    <span
                      aria-hidden="true"
                      className={cx(
                        "flex size-6 shrink-0 items-center justify-center rounded-full border-2 transition-colors duration-200 peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-fin-accent",
                        checked ? "border-fin-accent bg-fin-accent" : "border-fin-line",
                      )}
                    >
                      <span className={cx("size-2 rounded-full bg-fin-accent-ink", !checked && "opacity-0")} />
                    </span>
                    <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                      <span className="truncate text-fin-body font-semibold text-fin-fg">{entry.name}</span>
                      <span className="truncate text-fin-meta font-medium text-fin-muted">
                        {formatDayMonthYear(entry.date)} · {accountName(entry.accountId)}
                      </span>
                      {entry.description && (
                        <span className="truncate text-fin-meta text-fin-muted">{entry.description}</span>
                      )}
                    </span>
                    <span className="fin-num shrink-0 text-base text-fin-fg">{formatMoney(entry.amountCents)}</span>
                  </label>
                </li>
              );
            })}
          </ul>
        ) : (
          result && <p className="py-2 text-sm text-fin-muted">{t("finance.subscriptions.noCandidates")}</p>
        )}
      </fieldset>

      {result && pages > 1 && (
        <div className="flex items-center justify-between gap-2">
          <Action size="sm" variant="secondary" disabled={busy || loading || page === 1} onClick={() => changePage(page - 1)}>
            {t("finance.transactions.previous")}
          </Action>
          <span className="fin-num text-sm text-fin-muted">{t("finance.subs.page", { page: formatCount(page), pages: formatCount(pages) })}</span>
          <Action
            size="sm"
            variant="secondary"
            disabled={busy || loading || page >= pages}
            onClick={() => changePage(page + 1)}
          >
            {t("finance.transactions.next")}
          </Action>
        </div>
      )}

      <label className={fieldLabelClass}>
        {t("finance.subscriptions.cadence")}
        <Select
          value={cadence}
          disabled={busy}
          onChange={(event) => setCadence(event.target.value as FinanceSubscriptionCadence)}
        >
          {subscriptionCadences.map((value) => (
            <option key={value} value={value}>
              {t(`finance.subscriptions.${value}`)}
            </option>
          ))}
        </Select>
      </label>
      {cadence === "irregular" && <p className="text-sm text-fin-muted">{t("finance.subscriptions.irregularHelp")}</p>}

      {error && (
        <>
          <Notice error>{error}</Notice>
          <Action
            variant="secondary"
            size="sm"
            disabled={busy}
            onClick={() => {
              setLoading(true);
              setError("");
              setRetry((value) => value + 1);
            }}
          >
            {t("finance.retry")}
          </Action>
        </>
      )}

      <Action type="submit" size="lg" className="mt-1.5" disabled={busy || !selected}>
        {t("finance.subscriptions.add")}
      </Action>
    </form>
  );
}
