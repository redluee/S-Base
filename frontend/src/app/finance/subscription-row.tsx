"use client";

import { useEffect, useState } from "react";
import type { FinanceAccount, FinanceSubscription } from "@backend/types/finance";
import { t } from "@/lib/lang";
import { formatDayMonth, formatDayMonthYear, formatMoney } from "./lib/finance-format";
import { upcomingPayments } from "./lib/finance-subscriptions";
import { financeShapes } from "./shapes";
import { SubscriptionPayments } from "./subscription-payments";
import { mergePress, usePress } from "@/components/motion/use-press";
import { Action, cx, errorText, inputClass } from "./ui";

function upcomingLabel(date: string, today: string): string {
  return date.slice(0, 4) === today.slice(0, 4) ? formatDayMonth(date) : formatDayMonthYear(date);
}

export interface SubscriptionRowActions {
  toggle: (entry: FinanceSubscription) => Promise<void>;
  rename: (entry: FinanceSubscription, name: string) => Promise<void>;
  remove: (entry: FinanceSubscription) => Promise<void>;
}

export function SubscriptionRow({
  entry,
  accounts,
  today,
  index,
  selecting,
  selected,
  expanded,
  busy,
  onTap,
  actions,
}: {
  entry: FinanceSubscription;
  accounts: FinanceAccount[];
  today: string;
  index: number;
  selecting: boolean;
  selected: boolean;
  expanded: boolean;
  busy: boolean;
  onTap: () => void;
  actions: SubscriptionRowActions;
}) {
  const [pop, setPop] = useState(false);
  const accountNames = entry.accountIds
    .map((id) => accounts.find((account) => account.id === id)?.name)
    .filter(Boolean)
    .join(" / ");
  const on = !entry.inactive;
  const cadence = t(`finance.subscriptions.${entry.cadence}`);
  const nameTone = entry.active ? "text-fin-fg" : "text-fin-muted";

  useEffect(() => {
    if (!pop) return;
    const timer = setTimeout(() => setPop(false), 140);
    return () => clearTimeout(timer);
  }, [pop]);

  return (
    <li
      className={cx(
        "@container animate-fin-row overflow-hidden rounded-fin-card bg-fin-surface ring-2 ring-inset transition-[box-shadow] duration-250",
        selected ? "ring-fin-accent" : "ring-transparent",
      )}
      style={{ animationDelay: `${Math.min(index, 14) * 28}ms` }}
    >
      <div className="flex items-center gap-0.5 py-2 pr-2.5 pl-1.5">
        <button
          type="button"
          aria-pressed={on}
          aria-label={t(on ? "finance.subs.setInactive" : "finance.subs.setActive", { name: entry.name })}
          disabled={busy}
          onClick={() => {
            setPop(true);
            void actions.toggle(entry);
          }}
          className="fin-focus flex size-12 shrink-0 cursor-pointer items-center justify-center rounded-full disabled:cursor-wait"
        >
          <svg
            viewBox="0 0 24 24"
            aria-hidden="true"
            className={cx(
              "size-7 transition-[scale] duration-460 ease-fin-press",
              pop ? "scale-70" : "scale-100",
              entry.active ? "text-fin-accent" : "text-fin-ring",
            )}
          >
            <path d={financeShapes.circle} fill="currentColor" className={cx("transition-opacity duration-200", on ? "opacity-30" : "opacity-0")} />
            <path d="M12 2a10 10 0 1 0 .001 0ZM12 6.5a5.5 5.5 0 1 1-.001 0Z" fill="currentColor" fillRule="evenodd" />
          </svg>
        </button>
        <button
          type="button"
          onClick={onTap}
          aria-expanded={selecting ? undefined : expanded}
          aria-pressed={selecting ? selected : undefined}
          className="fin-focus flex min-h-12 min-w-0 flex-1 cursor-pointer items-center gap-3 rounded-[18px] p-2 text-left"
        >
          {selecting && (
            <span
              aria-hidden="true"
              className={cx(
                "flex size-6 shrink-0 items-center justify-center rounded-fin-check border-2 transition-[scale,background-color,border-color] duration-420 ease-fin-press",
                selected ? "scale-100 border-fin-accent bg-fin-accent" : "scale-90 border-fin-ring bg-transparent",
              )}
            >
              <svg viewBox="0 0 24 24" className={cx("size-3.5", selected ? "opacity-100" : "opacity-0")} fill="none">
                <polyline
                  points="5,12 10,17 19,7"
                  className="stroke-fin-accent-ink"
                  strokeWidth="3.5"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
            </span>
          )}
          <span className="flex min-w-0 flex-1 flex-col gap-0.5">
            <span className={cx("truncate text-base font-semibold", nameTone)}>{entry.name}</span>
            <span className="truncate text-fin-meta font-medium text-fin-muted">
              {cadence}
              {accountNames && ` · ${accountNames}`}
            </span>
            <span className="truncate text-fin-meta font-medium text-fin-subtle">
              {entry.active || entry.inactive
                ? t("finance.subs.lastPaid", { date: formatDayMonthYear(entry.lastDate) })
                : t("finance.subs.noRecent")}
            </span>
            <span className={cx("fin-num hidden text-base @max-[340px]:block", nameTone)}>
              {t("finance.subs.perMonth", { amount: formatMoney(entry.monthlyCents) })}
            </span>
          </span>
          <span className={cx("fin-num shrink-0 text-[17px] @max-[340px]:hidden", nameTone)}>
            {t("finance.subs.perMonth", { amount: formatMoney(entry.monthlyCents) })}
          </span>
        </button>
      </div>
      {expanded && !selecting && (
        <SubscriptionPanel entry={entry} accounts={accounts} accountNames={accountNames} today={today} busy={busy} actions={actions} />
      )}
    </li>
  );
}

function SubscriptionPanel({
  entry,
  accounts,
  accountNames,
  today,
  busy,
  actions,
}: {
  entry: FinanceSubscription;
  accounts: FinanceAccount[];
  accountNames: string;
  today: string;
  busy: boolean;
  actions: SubscriptionRowActions;
}) {
  const [draft, setDraft] = useState(entry.name);
  const [confirming, setConfirming] = useState(false);
  const [error, setError] = useState("");
  const trimmed = draft.trim();
  const saveOff = busy || !trimmed || trimmed === entry.name;
  const upcoming = entry.active ? upcomingPayments(entry, today) : [];
  const merged = entry.sourceKeys.length > 1;

  async function run(action: () => Promise<void>) {
    setError("");
    try {
      await action();
    } catch (err) {
      setError(errorText(err));
    }
  }

  function save() {
    if (saveOff) return;
    void run(() => actions.rename(entry, trimmed));
  }

  let schedule: string;
  if (entry.inactive) schedule = t("finance.subs.scheduleInactive");
  else if (!entry.active) schedule = t("finance.subs.scheduleLapsed");
  else if (entry.cadence === "irregular")
    schedule = t("finance.subs.scheduleIrregular", { amount: formatMoney(entry.monthlyCents), account: accountNames });
  else
    schedule = t("finance.subs.scheduleFixed", {
      amount: formatMoney(entry.paymentCents),
      cadence: t(`finance.subs.every.${entry.cadence}`),
      account: accountNames,
    });

  return (
    <div className="animate-fin-rise flex flex-col gap-[18px] border-t border-fin-divider px-4 pt-3.5 pb-[18px]">
      <label className="fin-eyebrow-sm flex flex-col gap-1.5 text-fin-muted">
        {t("finance.subs.name")}
        <span className="flex gap-2">
          <input
            type="text"
            value={draft}
            maxLength={120}
            disabled={busy}
            onChange={(event) => setDraft(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === "Enter") save();
            }}
            className={cx(inputClass, "h-11 flex-1")}
          />
          <Action size="sm" disabled={saveOff} onClick={save} className="normal-case tracking-normal">
            {t("finance.subs.save")}
          </Action>
        </span>
      </label>

      <div className="flex flex-col gap-2">
        <span className="fin-eyebrow-sm text-fin-muted">{t("finance.subs.schedule")}</span>
        <p className="text-sm text-fin-soft">{schedule}</p>
        {upcoming.length > 0 && (
          <ul className="grid grid-cols-3 gap-1.5">
            {upcoming.map((date, index) => (
              <li
                key={date}
                className={cx(
                  "flex min-w-0 flex-col gap-0.5 rounded-fin-field px-3 py-2.5",
                  index === 0 ? "bg-fin-accent/12" : "bg-fin-inset",
                )}
              >
                <span className={cx("text-xs font-semibold", index === 0 ? "text-fin-accent" : "text-fin-muted")}>
                  {t(index === 0 ? "finance.subs.next" : "finance.subs.then")}
                </span>
                <span className="fin-num truncate text-fin-body text-fin-fg">{upcomingLabel(date, today)}</span>
              </li>
            ))}
          </ul>
        )}
      </div>

      <SubscriptionPayments
        key={`${entry.id}|${entry.paymentCount}|${entry.lastDate}`}
        subscriptionId={entry.id}
        paymentCount={entry.paymentCount}
        totalCents={entry.totalCents}
        merged={merged}
        accounts={accounts}
      />

      {error && (
        <p role="alert" className="text-sm text-fin-danger">
          {error}
        </p>
      )}

      {confirming ? (
        <div
          role="alertdialog"
          aria-label={t("finance.subs.confirmDelete")}
          className="animate-fin-rise flex flex-col gap-3 rounded-fin-tile bg-fin-danger-bg p-3.5"
        >
          <span className="text-sm text-fin-danger-fg">{t("finance.subs.deleteText", { name: entry.name })}</span>
          <span className="flex flex-wrap gap-2">
            <KeepButton disabled={busy} onClick={() => setConfirming(false)} />
            <Action size="sm" variant="danger" disabled={busy} onClick={() => void run(() => actions.remove(entry))}>
              {t("finance.subs.deleteConfirm")}
            </Action>
          </span>
        </div>
      ) : (
        <Action variant="destructive" size="sm" className="self-start" disabled={busy} onClick={() => setConfirming(true)}>
          {t("finance.subs.delete")}
        </Action>
      )}
    </div>
  );
}

function KeepButton({ disabled, onClick }: { disabled: boolean; onClick: () => void }) {
  const press = usePress(disabled);
  return (
    <button
      type="button"
      autoFocus
      disabled={disabled}
      onClick={onClick}
      {...mergePress(press, {})}
      className="fin-press fin-focus h-11 cursor-pointer rounded-full bg-fin-danger-raised px-4 text-sm font-semibold text-fin-danger-fg disabled:opacity-40"
    >
      {t("finance.subs.keep")}
    </button>
  );
}
