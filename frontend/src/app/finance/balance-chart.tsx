"use client";

import { useId, useMemo, useRef, useState, type KeyboardEvent, type PointerEvent } from "react";
import type { FinanceTransaction } from "@backend/types/finance";
import { t } from "@/lib/lang";
import {
  CHART_HEIGHT,
  CHART_SAMPLES,
  areaPoints,
  chartScale,
  chartTicks,
  chartTop,
  chartY,
  chartYs,
  easeBack,
  filledBalances,
  linePoints,
  scrubCardLeft,
  scrubFraction,
  scrubIndex,
  stepScrub,
  yAt,
} from "./lib/finance-overview";
import { formatAxisMoney, formatDayLabel, formatMoney, formatSignedMoney } from "./lib/finance-format";
import { cx } from "./ui";
import { mixList, sameList, useTween } from "./use-tween";

const flat = Array.from({ length: CHART_SAMPLES }, () => CHART_HEIGHT);

export interface ScrubState {
  active: boolean;
  index: number;
}

/** One day of the series; `value` null when the balance is unknown (filled from the nearest earlier day). */
export interface BalancePoint {
  date: string;
  value: number | null;
}

export interface BalanceChartProps {
  /** Daily balances in cents, oldest first. */
  points: BalancePoint[];
  /** Changes when the range changes; replays the gridline fade. */
  periodKey: string;
  /** Labels under the left and right edge. */
  startLabel: string;
  endLabel: string;
  /** Account name for the slider label (omit for the total). */
  label?: string;
  /** Controlled scrub position; omit both to let the chart keep its own. */
  scrub?: ScrubState;
  onScrub?: (index: number | null) => void;
  /** Transactions per date for the scrub card: omit to hide the list, null while loading. */
  transactions?: Map<string, FinanceTransaction[]> | null;
  /** Shows "not loaded" instead of the list. */
  transactionsFailed?: boolean;
}

/**
 * Scrub chart from the design: area + line of the daily balance, dashed start line, end dot,
 * y-axis gutter, and a draggable cursor (role="slider") with a floating card for that day.
 * Renders nothing when no balance in `points` is known.
 */
export function BalanceChart({
  points,
  periodKey,
  startLabel,
  endLabel,
  label,
  scrub: controlled,
  onScrub: onControlledScrub,
  transactions,
  transactionsFailed = false,
}: BalanceChartProps) {
  const fillId = useId();
  const dragging = useRef(false);
  const [own, setOwn] = useState<ScrubState>({ active: false, index: 0 });
  const scrub = controlled ?? own;
  const dates = useMemo(() => points.map((point) => point.date), [points]);
  const filled = useMemo(() => filledBalances(points.map((point) => point.value)), [points]);
  const balances = useMemo(() => filled ?? [0], [filled]);
  const days = balances.length;
  const scale = useMemo(() => chartScale(balances), [balances]);
  const target = useMemo(() => chartYs(balances, scale), [balances, scale]);
  const ticks = useMemo(() => chartTicks(scale), [scale]);
  const ys = useTween(target, flat, mixList, easeBack, sameList);
  if (!filled) return null;
  const line = linePoints(ys);

  const index = Math.max(0, Math.min(scrub.index, days - 1));
  const fraction = scrubFraction(index, days);
  const date = dates[index];
  const dayLabel = formatDayLabel(date);
  const amount = formatMoney(balances[index]);
  const showList = transactions !== undefined || transactionsFailed;
  const entries = (transactions?.get(date) ?? []).filter((entry) => !entry.internalTransfer);
  const percent = `${(fraction * 100).toFixed(3)}%`;
  const countText = !showList || transactionsFailed || transactions === null
    ? ""
    : entries.length === 0
      ? t("finance.overview.noTransactions")
      : entries.length === 1
        ? t("finance.overview.transactionCountOne")
        : t("finance.overview.transactionCount", { count: String(entries.length) });

  function onScrub(next: number | null) {
    if (onControlledScrub) onControlledScrub(next);
    if (!controlled) setOwn(next === null ? { active: false, index } : { active: true, index: next });
  }

  function pointerAt(event: PointerEvent<HTMLDivElement>) {
    const rect = event.currentTarget.getBoundingClientRect();
    if (!rect.width) return;
    onScrub(scrubIndex((event.clientX - rect.left) / rect.width, days));
  }

  function onKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    const current = scrub.active ? index : null;
    if (event.key === "ArrowLeft" || event.key === "ArrowRight") {
      event.preventDefault();
      onScrub(stepScrub(current, event.key === "ArrowLeft" ? -1 : 1, days));
    } else if (event.key === "Home") {
      event.preventDefault();
      onScrub(0);
    } else if (event.key === "End") {
      event.preventDefault();
      onScrub(days - 1);
    } else if (event.key === "Escape" && scrub.active) {
      event.stopPropagation();
      onScrub(null);
    }
  }

  const shown = scrub.active ? "opacity-100 scale-100" : "opacity-0 scale-[0.85]";
  const overlayMotion = "transition-[opacity,scale] duration-[200ms,460ms] ease-fin-press";

  return (
    <figure className="m-0 flex flex-col gap-2.5">
      <div className="flex aspect-[5/4] max-h-[440px] w-full">
        <div
          role="slider"
          tabIndex={0}
          aria-label={label ? t("finance.overview.chartLabelFor", { account: label }) : t("finance.overview.chartLabel")}
          aria-valuemin={0}
          aria-valuemax={days - 1}
          aria-valuenow={index}
          aria-valuetext={t("finance.overview.scrubValue", {
            date: dayLabel,
            amount,
            transactions: countText,
          }).replace(/, $/, "")}
          onPointerDown={(event) => {
            dragging.current = true;
            event.currentTarget.setPointerCapture?.(event.pointerId);
            pointerAt(event);
          }}
          onPointerMove={(event) => {
            if (dragging.current || event.pointerType === "mouse") pointerAt(event);
          }}
          onPointerUp={(event) => {
            dragging.current = false;
            if (event.pointerType !== "mouse") onScrub(null);
          }}
          onPointerLeave={() => {
            if (!dragging.current) onScrub(null);
          }}
          onPointerCancel={() => {
            dragging.current = false;
            onScrub(null);
          }}
          onKeyDown={onKeyDown}
          onBlur={() => {
            if (!dragging.current) onScrub(null);
          }}
          className="fin-focus relative h-full min-w-0 flex-1 cursor-crosshair touch-pan-y rounded select-none focus-visible:outline-offset-4"
        >
          <div key={periodKey} aria-hidden="true" className="pointer-events-none absolute inset-0 animate-[fin-fade_820ms_var(--ease-fin-out)_both]">
            {ticks.map((value) => (
              <div key={value} className="absolute inset-x-0 border-t border-fin-grid" style={{ top: chartTop(chartY(value, scale)) }} />
            ))}
          </div>
          <svg
            viewBox={`0 0 1000 ${CHART_HEIGHT}`}
            preserveAspectRatio="none"
            aria-hidden="true"
            className="absolute inset-0 block size-full overflow-hidden"
          >
            <defs>
              <linearGradient id={fillId} x1="0" y1="0" x2="0" y2="1">
                <stop offset="0" className="[stop-color:var(--color-fin-accent)]" stopOpacity="0.5" />
                <stop offset="0.6" className="[stop-color:var(--color-fin-accent)]" stopOpacity="0.12" />
                <stop offset="1" className="[stop-color:var(--color-fin-accent)]" stopOpacity="0" />
              </linearGradient>
            </defs>
            <polygon points={areaPoints(line)} fill={`url(#${fillId})`} />
            <polyline
              points={line}
              fill="none"
              strokeWidth="3"
              strokeLinejoin="round"
              strokeLinecap="round"
              vectorEffect="non-scaling-stroke"
              className="stroke-fin-accent"
            />
          </svg>
          <div aria-hidden="true" className="absolute inset-x-0 border-t-2 border-dashed border-fin-dash" style={{ top: chartTop(ys[0]) }} />
          <div
            aria-hidden="true"
            className="absolute left-full -mt-[11px] -ml-[11px] size-[22px] rounded-full border-4 border-fin-bg bg-fin-accent shadow-[0_0_0_7px_color-mix(in_oklab,var(--color-fin-accent)_18%,transparent)]"
            style={{ top: chartTop(ys[ys.length - 1]) }}
          />
          <div
            aria-hidden="true"
            className={cx("pointer-events-none absolute inset-y-0 -ml-px w-0.5 bg-fin-cursor transition-opacity duration-200", scrub.active ? "opacity-100" : "opacity-0")}
            style={{ left: percent }}
          />
          <div
            aria-hidden="true"
            className={cx(
              "pointer-events-none absolute z-[2] -mt-[9px] -ml-[9px] size-[18px] rounded-full border-4 border-fin-accent bg-fin-fg shadow-[0_0_0_8px_color-mix(in_oklab,var(--color-fin-accent)_20%,transparent)]",
              overlayMotion,
              shown,
            )}
            style={{ left: percent, top: chartTop(yAt(ys, fraction)) }}
          />
          <div
            aria-hidden="true"
            className={cx(
              "pointer-events-none absolute top-0 z-[3] flex w-[180px] origin-top flex-col gap-2 rounded-fin-tile border border-fin-hairline bg-fin-tooltip px-3.5 py-3",
              overlayMotion,
              shown,
            )}
            style={{ left: scrubCardLeft(fraction) }}
          >
            <div className="flex flex-col gap-0.5">
              <span className="text-xs font-semibold text-fin-muted">{dayLabel}</span>
              <span className="fin-num text-fin-stat whitespace-nowrap text-fin-strong">{amount}</span>
            </div>
            {showList && <div className="flex flex-col gap-1.5 border-t border-fin-hairline pt-2 text-xs font-medium">
              {transactionsFailed ? (
                <span className="text-fin-muted">{t("finance.overview.transactionsFailed")}</span>
              ) : transactions === null ? (
                <span className="text-fin-muted">{t("finance.overview.loadingTransactions")}</span>
              ) : entries.length === 0 ? (
                <span className="text-fin-muted">{t("finance.overview.noTransactions")}</span>
              ) : (
                <>
                  {entries.slice(0, 3).map((entry) => (
                    <div key={entry.id} className="flex justify-between gap-2">
                      <span className="min-w-0 truncate text-fin-soft">{entry.name || entry.description}</span>
                      <span className={cx("shrink-0 font-bold tabular-nums", entry.amountCents > 0 ? "text-fin-accent" : "text-fin-soft")}>
                        {formatSignedMoney(entry.amountCents)}
                      </span>
                    </div>
                  ))}
                  {entries.length > 3 && (
                    <span className="text-fin-muted">{t("finance.overview.more", { count: String(entries.length - 3) })}</span>
                  )}
                </>
              )}
            </div>}
          </div>
        </div>
        <div key={periodKey} aria-hidden="true" className="relative h-full w-[60px] shrink-0 animate-[fin-fade_820ms_var(--ease-fin-out)_both]">
          {ticks.map((value) => (
            <div key={value} className="absolute right-0 left-[22px] flex h-0 items-center" style={{ top: chartTop(chartY(value, scale)) }}>
              <span className="text-[11px] leading-none font-semibold whitespace-nowrap text-fin-subtle tabular-nums">{formatAxisMoney(value)}</span>
            </div>
          ))}
        </div>
      </div>
      <figcaption className="flex justify-between gap-3 pr-[60px] text-fin-meta font-semibold text-fin-muted">
        <span>{startLabel}</span>
        <span>{endLabel}</span>
      </figcaption>
    </figure>
  );
}
