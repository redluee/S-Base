"use client";

import { useEffect, useMemo, useState } from "react";
import type { CSSProperties } from "react";
import type { FinanceTransaction } from "@backend/types/finance";
import { Search, X } from "lucide-react";
import { t } from "@/lib/lang";
import { ActivityRow } from "./activity-row";
import { ActivitySearch } from "./activity-search";
import {
  ACTIVITY_PAGE,
  activityGroupings,
  activityKind,
  activitySorts,
  activityTotals,
  activityTypes,
  buildActivity,
  visibleActivity,
  type ActivityGroup,
  type ActivityGrouping,
  type ActivitySort,
  type ActivityType,
} from "./lib/finance-activity";
import {
  EMPTY_VALUE,
  formatAbsMoney,
  formatCount,
  formatDayLabel,
  formatDayMonth,
  formatDayMonthYear,
  formatOutgoingMoney,
  formatSignedMoney,
} from "./lib/finance-format";
import { emptySearch, isSearching, searchTransactions } from "./lib/finance-search";
import type { ActivityProps } from "./screen-types";
import { Segmented } from "./segmented";
import { useFinanceTransactions } from "./use-finance-transactions";
import { Action, EmptyNote, Notice, RoundButton, ScreenTitle, Select, cx, fieldLabelClass } from "./ui";

const ROW_STAGGER = 14;
const SEARCH_START = "1900-01-01";

export function Activity(props: ActivityProps) {
  const { data, report, today, period, periodLabel, periodSelector } = props;
  const [type, setType] = useState<ActivityType>("all");
  const [sort, setSort] = useState<ActivitySort>("newest");
  const [group, setGroup] = useState<ActivityGrouping>("day");
  const [view, setView] = useState({ key: "", limit: ACTIVITY_PAGE, base: 0 });
  const [open, setOpen] = useState<ReadonlySet<number>>(() => new Set());
  const [searchOpen, setSearchOpen] = useState(false);
  const [search, setSearch] = useState(emptySearch);
  const searching = isSearching(search);
  const all = useFinanceTransactions(SEARCH_START, today);
  const transactions = searching ? all.transactions : props.transactions;
  const invalidateTransactions = searching ? all.invalidate : props.invalidateTransactions;
  const [kept, setKept] = useState<FinanceTransaction[] | null>(props.transactions.entries);

  const { load } = transactions;
  useEffect(() => load(), [load]);

  if (transactions.entries && transactions.entries !== kept) setKept(transactions.entries);
  const entries = transactions.entries ?? (transactions.error ? null : kept);
  const loading = !transactions.entries && !transactions.error;
  const found = useMemo(
    () => (entries && searching ? searchTransactions(entries, search) : entries),
    [entries, searching, search],
  );
  const activity = useMemo(
    () => (found ? buildActivity(found, { type, sort, group }) : null),
    [found, type, sort, group],
  );
  const totals = activityTotals(type, searching ? undefined : report.activity, loading ? null : activity);

  const listKey = `${transactions.start}|${transactions.end}|${type}|${sort}|${group}|${Object.values(search).join("|")}`;
  const limit = view.key === listKey ? view.limit : ACTIVITY_PAGE;
  const base = view.key === listKey ? view.base : 0;
  const { visible, shown } = visibleActivity(activity?.groups ?? [], limit);
  const left = (activity?.list.length ?? 0) - shown;

  const accountName = (id: number | undefined) =>
    data.accounts.find((account) => account.id === id)?.name ?? t("finance.activityScreen.unknownAccount");
  const groupTitle = (part: ActivityGroup) => {
    if (group === "day") return formatDayLabel(part.first.date);
    if (group === "source") return part.first.name.trim() || t("finance.transactions.unnamed");
    if (group === "account") return accountName(part.first.accountId);
    if (group === "type") return t(`finance.activityScreen.kind.${activityKind(part.first)}`);
    return "";
  };
  const groupSub = (part: ActivityGroup) => {
    const items = part.rows.length === 1
      ? t("finance.activityScreen.items.one")
      : t("finance.activityScreen.items.other", { count: formatCount(part.rows.length) });
    const total = part.netCents !== 0 || !part.movedCents
      ? formatSignedMoney(part.netCents)
      : t("finance.activityScreen.moved", { amount: formatAbsMoney(part.movedCents) });
    return `${items} · ${total}`;
  };
  const rowMeta = (entry: FinanceTransaction) => {
    const own = accountName(entry.accountId);
    let meta = own;
    if (activityKind(entry) === "transfer") {
      if (entry.counterpartyAccountId === undefined) meta = `${own} · ${t("finance.transactions.transfer")}`;
      else {
        const other = accountName(entry.counterpartyAccountId);
        meta = entry.amountCents < 0 ? `${own} → ${other}` : `${other} → ${own}`;
      }
    }
    if (group !== "day") meta += ` · ${!searching && period.period === "month" ? formatDayMonth(entry.date) : formatDayMonthYear(entry.date)}`;
    return meta;
  };
  const toggle = (id: number) =>
    setOpen((value) => {
      const next = new Set(value);
      if (!next.delete(id)) next.add(id);
      return next;
    });
  const delay = (index: number): CSSProperties =>
    ({ animationDelay: `${Math.min(Math.max(index - base, 0), ROW_STAGGER) * 28}ms` });

  const typeFilter = (
    <Segmented
      label={t("finance.activityScreen.typeLabel")}
      tone="neutral"
      value={type}
      onChange={setType}
      options={activityTypes.map((value) => ({
        value,
        label: t(`finance.activityScreen.type.${value}`),
        fullLabel: value === "transfer" ? t("finance.activityScreen.type.transferFull") : undefined,
      }))}
    />
  );
  const viewSelects = (
    <div className="grid grid-cols-2 gap-2">
      <label className={fieldLabelClass}>
        {t("finance.activityScreen.sortLabel")}
        <Select tone="surface" value={sort} onChange={(event) => setSort(event.target.value as ActivitySort)}>
          {activitySorts.map((value) => (
            <option key={value} value={value}>{t(`finance.activityScreen.sort.${value}`)}</option>
          ))}
        </Select>
      </label>
      <label className={fieldLabelClass}>
        {t("finance.activityScreen.groupLabel")}
        <Select tone="surface" value={group} onChange={(event) => setGroup(event.target.value as ActivityGrouping)}>
          {activityGroupings.map((value) => (
            <option key={value} value={value}>{t(`finance.activityScreen.group.${value}`)}</option>
          ))}
        </Select>
      </label>
    </div>
  );

  return (
    <section aria-label={t("finance.transactions")} className="mx-auto flex w-full max-w-[720px] flex-col gap-5">
      <div className="flex items-center justify-between gap-3">
        <ScreenTitle>{t("finance.transactions")}</ScreenTitle>
        <RoundButton
          label={t(searchOpen ? "finance.search.close" : "finance.search.open")}
          aria-expanded={searchOpen}
          aria-controls="finance-search"
          onClick={() => {
            if (searchOpen) setSearch(emptySearch);
            setSearchOpen(!searchOpen);
          }}
        >
          {searchOpen ? <X className="size-5" aria-hidden="true" /> : <Search className="size-5" aria-hidden="true" />}
        </RoundButton>
      </div>
      {searchOpen ? (
        <>
          <ActivitySearch
            value={search}
            onChange={setSearch}
            missingMethods={!!entries?.some((entry) => !entry.method)}
            direction={typeFilter}
            directionLabel={type === "all" ? "" : t(`finance.activityScreen.type.${type}`)}
            view={viewSelects}
          />
          {!searching && periodSelector}
          <p role="status" className="px-1 text-fin-meta font-semibold text-fin-muted tabular-nums">
            {totals
              ? t("finance.search.summary", {
                  count: formatCount(totals.count),
                  income: formatSignedMoney(totals.inCents),
                  spending: formatOutgoingMoney(totals.outCents),
                })
              : EMPTY_VALUE}
          </p>
        </>
      ) : (
        <>
          {periodSelector}

          <div className={cx("grid grid-cols-2 gap-2 transition-opacity duration-300 sm:grid-cols-3", loading && totals && "opacity-60")}>
            <ActivityStat
              label={t("finance.activityScreen.count")}
              value={totals ? formatCount(totals.count) : EMPTY_VALUE}
              compact
            />
            <ActivityStat label={t("finance.activityScreen.in")} value={totals ? formatSignedMoney(totals.inCents) : EMPTY_VALUE} accent />
            <ActivityStat label={t("finance.activityScreen.out")} value={totals ? formatOutgoingMoney(totals.outCents) : EMPTY_VALUE} />
          </div>

          {typeFilter}
          {viewSelects}
        </>
      )}

      {transactions.error && (
        <div className="flex flex-col items-start gap-3">
          <Notice error>{transactions.error}</Notice>
          <Action variant="secondary" onClick={invalidateTransactions}>{t("finance.retry")}</Action>
        </div>
      )}

      {!entries && loading && <ActivitySkeleton />}

      {entries && activity && activity.list.length === 0 && (
        <EmptyNote>{t(entries.length === 0 && !searching ? "finance.transactions.empty" : "finance.activityScreen.noMatch")}</EmptyNote>
      )}

      {activity && activity.list.length > 0 && (
        <div
          key={listKey}
          aria-busy={loading}
          aria-label={searching ? t("finance.search.results") : t("finance.activityScreen.listLabel", { period: periodLabel })}
          role="region"
          inert={loading}
          className={cx("flex flex-col gap-[18px] transition-opacity duration-300", loading && "opacity-60")}
        >
          {visible.map(({ group: part, rows, offset }) => (
            <div key={part.key} className="flex flex-col gap-2">
              {group !== "none" && (
                <div style={delay(offset)} className="flex animate-fin-row flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5 px-1">
                  <h3 className="min-w-0 text-fin-meta font-bold tracking-[0.06em] text-fin-subtle uppercase">{groupTitle(part)}</h3>
                  <span className="flex-none text-fin-meta font-semibold text-fin-muted tabular-nums">{groupSub(part)}</span>
                </div>
              )}
              <ul className="flex flex-col gap-0.5 overflow-hidden rounded-fin-group">
                {rows.map((entry, index) => (
                  <ActivityRow
                    key={entry.id}
                    entry={entry}
                    meta={rowMeta(entry)}
                    accountName={accountName(entry.accountId)}
                    open={open.has(entry.id)}
                    onToggle={() => toggle(entry.id)}
                    style={delay(offset + index)}
                  />
                ))}
              </ul>
            </div>
          ))}
        </div>
      )}

      {activity && left > 0 && (
        <Action
          variant="secondary"
          className="self-center px-6"
          onClick={() => setView({ key: listKey, limit: limit + ACTIVITY_PAGE, base: shown })}
        >
          {t("finance.activityScreen.more", { count: formatCount(Math.min(left, ACTIVITY_PAGE)), left: formatCount(left) })}
        </Action>
      )}
    </section>
  );
}

/** Stat tile with exact-cent figures that wrap instead of truncating: In/Uit get half a phone row, the count a compact full row. */
function ActivityStat({ label, value, accent = false, compact = false }: { label: string; value: string; accent?: boolean; compact?: boolean }) {
  return (
    <div
      className={cx(
        "flex min-w-0 gap-1.5 rounded-fin-group bg-fin-surface px-3 sm:px-3.5",
        compact
          ? "order-last col-span-2 flex-row items-center justify-between py-3 sm:order-first sm:col-span-1 sm:flex-col sm:items-stretch sm:justify-start sm:pt-3.5 sm:pb-4"
          : "flex-col pt-3.5 pb-4",
      )}
    >
      <span className="fin-eyebrow-sm text-fin-muted">{label}</span>
      <span className={cx("fin-num text-fin-stat-fit [overflow-wrap:anywhere]", accent ? "text-fin-income" : "text-fin-strong")}>{value}</span>
    </div>
  );
}

function ActivitySkeleton() {
  return (
    <div aria-hidden="true" className="flex flex-col gap-2">
      <span className="h-4 w-40 animate-pulse rounded-full bg-fin-surface" />
      <div className="flex flex-col gap-0.5 overflow-hidden rounded-fin-group">
        {Array.from({ length: 6 }, (_, index) => <span key={index} className="h-[68px] animate-pulse bg-fin-surface" />)}
      </div>
    </div>
  );
}
