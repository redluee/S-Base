"use client";

import { useRef, useState } from "react";
import { financeAccountAppearance } from "@backend/shared/finance";
import { t } from "@/lib/lang";
import { AccountEditorSheet } from "./account-editor-sheet";
import { AccountHistory } from "./account-history";
import { accountColorClass, accountIconTones, accountShapePaths } from "./account-icon";
import { usePop } from "./account-pop";
import { financeAccountCards, financeAccountsTotal, isCurrentMonthReport, type FinanceAccountCard } from "./lib/finance-accounts";
import { formatDayMonthYear, formatMoney, formatMonthName, formatOutgoingMoney, formatSignedMoney } from "./lib/finance-format";
import type { AccountsProps } from "./screen-types";
import { Action, Notice, ScreenTitle, cx } from "./ui";
import { useAccountsDashboard } from "./use-accounts-dashboard";
import { usePress } from "@/components/motion/use-press";

function capitalised(text: string) {
  return text.charAt(0).toUpperCase() + text.slice(1);
}

function cardName(card: FinanceAccountCard) {
  if (card.tracked) return card.account.name;
  return t(card.account.type === "savings" ? "finance.inferredSavings" : "finance.inferredOwnAccount", { number: card.account.name });
}

export function Accounts({ data, report, today, refreshData, toast }: AccountsProps) {
  const reuse = isCurrentMonthReport(report, today);
  const own = useAccountsDashboard("month", today, data, !reuse);
  const [expanded, setExpanded] = useState<ReadonlySet<number>>(() => new Set());
  const all = useAccountsDashboard("all", today, data, expanded.size > 0);
  const [editing, setEditing] = useState<{ id: number; open: boolean; key: number } | null>(null);

  const month = reuse ? report : own.report;
  const cards = financeAccountCards(data, month);
  const total = financeAccountsTotal(cards, month);
  const label = capitalised(formatMonthName(today));
  const account = editing ? data.accounts.find((entry) => entry.id === editing.id) : undefined;

  function toggle(id: number) {
    setExpanded((previous) => {
      const next = new Set(previous);
      if (!next.delete(id)) next.add(id);
      return next;
    });
  }

  return (
    <section aria-label={t("finance.accounts")} className="mx-auto flex w-full max-w-[960px] flex-col gap-5">
      <ScreenTitle>{t("finance.accounts")}</ScreenTitle>
      <div className="flex flex-col gap-1.5">
        <span className="fin-eyebrow text-fin-muted">{t("finance.accounts.total")}</span>
        <span className="fin-num text-fin-total text-fin-strong">{formatMoney(total)}</span>
      </div>
      {!reuse && own.error && (
        <div className="flex flex-col items-start gap-3">
          <Notice error>{t("finance.accounts.monthError", { error: own.error })}</Notice>
          <Action variant="secondary" size="sm" onClick={own.retry}>
            {t("finance.retry")}
          </Action>
        </div>
      )}
      <ul className="grid grid-cols-[repeat(auto-fill,minmax(min(300px,100%),1fr))] items-start gap-3">
        {cards.map((card) => (
          <AccountCard
            key={card.account.id}
            card={card}
            month={label}
            failed={!reuse && !!own.error}
            expanded={expanded.has(card.account.id)}
            onToggle={() => toggle(card.account.id)}
            history={all}
            onEdit={() => setEditing((previous) => ({ id: card.account.id, open: true, key: (previous?.key ?? 0) + 1 }))}
          />
        ))}
      </ul>
      <p className="text-fin-meta text-fin-muted">{t("finance.accounts.transfersNote")}</p>
      {editing && account && (
        <AccountEditorSheet
          key={editing.key}
          account={account}
          open={editing.open}
          onClose={() => setEditing((previous) => previous && { ...previous, open: false })}
          refresh={refreshData}
          toast={toast}
        />
      )}
    </section>
  );
}

function AccountCard({
  card,
  month,
  failed,
  expanded,
  onToggle,
  history,
  onEdit,
}: {
  card: FinanceAccountCard;
  month: string;
  failed: boolean;
  expanded: boolean;
  onToggle: () => void;
  history: ReturnType<typeof useAccountsDashboard>;
  onEdit: () => void;
}) {
  const { account } = card;
  const appearance = financeAccountAppearance(account);
  const tint = accountColorClass[appearance.color];
  const [back, front] = accountShapePaths[appearance.icon];
  const ghost = useRef<SVGSVGElement>(null);
  const tilePress = usePress();
  const namePress = usePress();
  const togglePress = usePress();
  usePop(ghost, `${appearance.icon}-${appearance.color}`, 0.8, 560, "cubic-bezier(0.34, 1.5, 0.64, 1)");
  const name = cardName(card);
  const flowKnown = card.incomeCents !== null && card.spendingCents !== null;
  const glyph = (
    <svg width={30} height={30} viewBox="0 0 24 24" aria-hidden="true">
      <path d={back} fill="currentColor" fillOpacity={accountIconTones.solid[0]} fillRule="evenodd" />
      <path d={front} fill="currentColor" fillOpacity={accountIconTones.solid[1]} fillRule="evenodd" />
    </svg>
  );
  const meta = [
    card.tracked ? t(`finance.${account.type}`) : t("finance.accounts.untracked"),
    account.bank,
    account.archived ? t("finance.archived") : null,
  ].filter(Boolean);

  return (
    <li className="relative flex flex-col gap-5 overflow-hidden rounded-fin-card bg-fin-surface px-[18px] pt-[18px] pb-3">
      <svg
        ref={ghost}
        aria-hidden="true"
        width={132}
        height={132}
        viewBox="0 0 24 24"
        className={cx("pointer-events-none absolute -right-3.5 -bottom-[18px]", tint, expanded && "hidden")}
      >
        <path d={back} fill="currentColor" fillOpacity={accountIconTones.ghost[0]} fillRule="evenodd" />
        <path d={front} fill="currentColor" fillOpacity={accountIconTones.ghost[1]} fillRule="evenodd" />
      </svg>
      <div className="relative flex items-center gap-3.5">
        {card.tracked ? (
          <button
            type="button"
            aria-label={t("finance.accounts.editIcon", { name })}
            aria-haspopup="dialog"
            onClick={onEdit}
            {...tilePress}
            className={cx(
              "fin-press fin-focus relative flex size-[52px] shrink-0 cursor-pointer items-center justify-center rounded-fin-tile bg-[color-mix(in_srgb,currentColor_14%,transparent)]",
              tint,
            )}
          >
            {glyph}
            <span
              aria-hidden="true"
              className="absolute -top-1.5 -right-1.5 flex size-[18px] items-center justify-center rounded-full bg-fin-fg text-fin-bg shadow-[0_0_0_3px_var(--color-fin-surface)]"
            >
              <svg width={9} height={9} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={3} strokeLinecap="round" strokeLinejoin="round">
                <path d="M4 20h4L19 9l-4-4L4 16Z" />
              </svg>
            </span>
          </button>
        ) : (
          <span
            className={cx(
              "flex size-[52px] shrink-0 items-center justify-center rounded-fin-tile bg-[color-mix(in_srgb,currentColor_14%,transparent)]",
              tint,
            )}
          >
            {glyph}
          </span>
        )}
        {card.tracked ? (
          <button
            type="button"
            aria-label={t("finance.accounts.editName", { name })}
            aria-haspopup="dialog"
            onClick={onEdit}
            {...namePress}
            className="fin-press fin-focus flex min-h-11 min-w-0 flex-1 cursor-pointer flex-col items-start gap-0.5 rounded-fin-check py-1 text-left"
          >
            <AccountTitle name={name} meta={meta.join(" · ")} />
          </button>
        ) : (
          <div className="flex min-h-11 min-w-0 flex-1 flex-col items-start gap-0.5 py-1">
            <AccountTitle name={name} meta={meta.join(" · ")} />
          </div>
        )}
      </div>
      <div className="relative flex flex-col gap-1">
        <span className="fin-eyebrow-sm text-fin-muted">{t("finance.accounts.balance")}</span>
        <span className={cx("fin-num text-fin-figure", card.balanceCents === null ? "text-fin-muted" : "text-fin-strong")}>
          {formatMoney(card.balanceCents)}
        </span>
        {card.lastDate && (
          <span className="text-fin-meta font-medium text-fin-muted">
            {t("finance.accounts.updated", { date: formatDayMonthYear(card.lastDate) })}
          </span>
        )}
      </div>
      <div className="relative flex flex-wrap gap-x-4 gap-y-1.5 text-fin-meta font-medium text-fin-subtle">
        {flowKnown ? (
          <>
            <span>{t("finance.accounts.monthIn", { month, amount: formatSignedMoney(card.incomeCents ?? 0) })}</span>
            <span>{t("finance.accounts.monthOut", { amount: formatOutgoingMoney(card.spendingCents ?? 0) })}</span>
          </>
        ) : (
          !failed && <span>{t("finance.accounts.monthPending", { month })}</span>
        )}
      </div>
      <div className="relative -mx-2 flex flex-col gap-3 border-t border-fin-divider px-2 pt-1">
        <button
          type="button"
          aria-expanded={expanded}
          aria-label={t(expanded ? "finance.accounts.hideHistoryLabel" : "finance.accounts.showHistoryLabel", { name })}
          onClick={onToggle}
          {...togglePress}
          className="fin-press fin-focus flex min-h-11 cursor-pointer items-center justify-between gap-3 rounded-fin-check text-fin-meta font-semibold text-fin-subtle"
        >
          {t("finance.accounts.showHistory")}
          <svg
            width={14}
            height={14}
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth={2.5}
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
            className={cx("transition-transform duration-300 ease-fin-out", expanded && "rotate-180")}
          >
            <path d="m6 9 6 6 6-6" />
          </svg>
        </button>
        {expanded && <AccountHistory accountId={account.id} name={name} {...history} />}
      </div>
    </li>
  );
}

function AccountTitle({ name, meta }: { name: string; meta: string }) {
  return (
    <>
      <span className="max-w-full line-clamp-2 break-words text-base font-semibold text-fin-fg">{name}</span>
      <span className="max-w-full line-clamp-2 break-words text-fin-meta font-medium text-fin-muted">{meta}</span>
    </>
  );
}
