"use client";

import { useEffect, useMemo, useState } from "react";
import type { FinanceBreakdown, FinanceBreakdownDirection } from "@backend/types/finance";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import { BREAKDOWN_SEARCH_MIN, breakdownItems, filterBreakdownItems } from "./lib/finance-breakdown";
import { formatAbsMoney, formatCount, formatDateRange } from "./lib/finance-format";
import { fitFigureSize } from "./lib/finance-overview";
import { ShapeIcon } from "./shapes";
import { Sheet } from "./sheet";
import { Action, EmptyNote, Notice, cx, errorText, inputClass } from "./ui";

interface Loaded {
  key: string;
  result?: FinanceBreakdown;
  error?: string;
}

/** Incoming/outgoing bottom sheet: period total and counterparties ranked with share bars. */
export function BreakdownSheet({
  direction,
  onClose,
  start,
  end,
  periodLabel,
}: {
  direction: FinanceBreakdownDirection | null;
  onClose: () => void;
  start: string;
  end: string;
  periodLabel: string;
}) {
  const [shownDirection, setShownDirection] = useState<FinanceBreakdownDirection>(direction ?? "income");
  if (direction && direction !== shownDirection) setShownDirection(direction);
  const [attempt, setAttempt] = useState(0);
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [entered, setEntered] = useState<string | null>(null);
  const [search, setSearch] = useState({ key: "", query: "" });
  const key = `${shownDirection}:${start}:${end}:${attempt}`;
  const open = direction !== null;
  if (!open && entered !== null) setEntered(null);

  useEffect(() => {
    if (!open) return;
    let active = true;
    financeApi
      .breakdown(shownDirection, start, end)
      .then((result) => {
        if (active) setLoaded({ key, result });
      })
      .catch((reason) => {
        if (active) setLoaded({ key, error: errorText(reason) });
      });
    return () => {
      active = false;
    };
  }, [open, shownDirection, start, end, key]);

  const current = loaded?.key === key ? loaded : null;
  const result = current?.result;

  useEffect(() => {
    if (!open || !result) return;
    const frame = requestAnimationFrame(() => requestAnimationFrame(() => setEntered(key)));
    return () => cancelAnimationFrame(frame);
  }, [open, result, key]);

  const items = useMemo(() => (result ? breakdownItems(result.groups, result.totalCents) : []), [result]);
  const searchKey = `${shownDirection}:${start}:${end}:${open}`;
  const query = search.key === searchKey ? search.query : "";
  const searchable = items.length > BREAKDOWN_SEARCH_MIN;
  const shownItems = useMemo(() => (searchable ? filterBreakdownItems(items, query) : items), [items, query, searchable]);
  const incoming = shownDirection === "income";
  const animateIn = open && entered === key;

  return (
    <Sheet
      open={open}
      onClose={onClose}
      title={t(incoming ? "finance.overview.incoming" : "finance.overview.outgoing")}
      caption={t(incoming ? "finance.overview.incomingCaption" : "finance.overview.outgoingCaption", { period: periodLabel })}
      icon={<ShapeIcon shape={incoming ? "circle" : "square"} className={incoming ? "text-fin-accent" : "text-fin-out"} />}
    >
      {current?.error ? (
        <div className="flex flex-col items-start gap-3">
          <Notice error>{current.error}</Notice>
          <Action variant="outline" size="sm" onClick={() => setAttempt((value) => value + 1)}>
            {t("finance.retry")}
          </Action>
        </div>
      ) : !result ? (
        <div aria-busy="true" className="flex flex-col gap-[18px]">
          <span className="h-[52px] w-48 animate-pulse rounded-fin-tile bg-fin-raised" />
          {Array.from({ length: 4 }, (_, index) => (
            <span key={index} className="h-9 animate-pulse rounded-fin-tile bg-fin-surface" />
          ))}
        </div>
      ) : (
        <>
          <div className="@container flex flex-col gap-1.5">
            <p
              className="fin-num text-fin-total whitespace-nowrap text-fin-strong"
              style={{ fontSize: fitFigureSize(formatAbsMoney(result.totalCents), "var(--text-fin-total)") }}
            >
              {formatAbsMoney(result.totalCents)}
            </p>
            <p className="m-0 text-fin-meta font-medium text-fin-muted">
              <span className="whitespace-nowrap">{formatDateRange(result.startDate, result.endDate)}</span>
              {items.length > 0 && (
                <>
                  {" · "}
                  {t("finance.overview.breakdownSummary", {
                    count: formatCount(result.transactionCount),
                    groups: formatCount(items.length),
                  })}
                </>
              )}
            </p>
          </div>
          {searchable && (
            <label className="relative block">
              <span className="sr-only">{t("finance.overview.breakdownSearch")}</span>
              <svg
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth={2.25}
                strokeLinecap="round"
                aria-hidden="true"
                className="pointer-events-none absolute top-1/2 left-4 size-4 -translate-y-1/2 text-fin-muted"
              >
                <circle cx="11" cy="11" r="6.5" />
                <line x1="16" y1="16" x2="20.5" y2="20.5" />
              </svg>
              <input
                type="search"
                value={query}
                onChange={(event) => setSearch({ key: searchKey, query: event.target.value })}
                placeholder={t("finance.overview.breakdownSearch")}
                className={cx(inputClass, "w-full pl-10")}
              />
            </label>
          )}
          {items.length === 0 ? (
            <EmptyNote>{t(incoming ? "finance.breakdown.incomeEmpty" : "finance.breakdown.spendingEmpty")}</EmptyNote>
          ) : shownItems.length === 0 ? (
            <EmptyNote>{t("finance.overview.breakdownNoMatch")}</EmptyNote>
          ) : (
            <ol className="m-0 flex list-none flex-col gap-[18px] p-0">
              {shownItems.map((item, index) => {
                const delay = { transitionDelay: animateIn ? `${140 + Math.min(index, 14) * 45}ms` : "0ms" };
                return (
                  <li
                    key={item.key}
                    style={delay}
                    className={cx(
                      "flex flex-col gap-2 transition-[opacity,translate] duration-[360ms,560ms] ease-fin-slide",
                      animateIn ? "translate-y-0 opacity-100" : "translate-y-[18px] opacity-0",
                    )}
                  >
                    <div className="flex items-baseline gap-3">
                      <span className="w-6 shrink-0 font-fin-display text-fin-meta font-bold text-fin-muted">{item.rank}</span>
                      <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                        <span className="truncate text-base font-semibold">{item.name || t("finance.breakdown.unnamed")}</span>
                        <span className="flex min-w-0 text-fin-meta font-medium text-fin-muted tabular-nums">
                          {item.iban && <span className="truncate">{item.iban}</span>}
                          <span className="shrink-0 whitespace-pre">
                            {(item.iban ? " · " : "") + t("finance.overview.breakdownPayments", { count: formatCount(item.count) })}
                          </span>
                        </span>
                      </span>
                      <span className="flex shrink-0 flex-col items-end gap-0.5">
                        <span className="fin-num text-[17px] whitespace-nowrap">{formatAbsMoney(item.totalCents)}</span>
                        <span className="text-fin-meta font-medium text-fin-muted">{item.share}</span>
                      </span>
                    </div>
                    <div aria-hidden="true" className="ml-9 h-2 overflow-hidden rounded-full bg-fin-raised">
                      <div
                        className={cx(
                          "h-full rounded-full transition-[width] duration-760 ease-fin-bounce",
                          incoming ? "bg-fin-accent" : "bg-fin-out",
                        )}
                        style={{ ...delay, width: animateIn ? `${item.width}%` : "0%" }}
                      />
                    </div>
                  </li>
                );
              })}
            </ol>
          )}
        </>
      )}
    </Sheet>
  );
}
