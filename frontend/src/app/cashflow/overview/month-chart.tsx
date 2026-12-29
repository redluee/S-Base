"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { type KeyboardEvent, type PointerEvent, useRef, useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro, formatMonth, formatWhole } from "../cashflow-format";
import { CARD, FOCUS, SECTION_TITLE, TEXT_BUTTON } from "../styles";
import { axisTicks, type MonthFigures, monthToShow } from "./month-figures";

/** Checked for colour blindness and contrast on the card. What still has to be paid is the same blue, but not filled in yet. */
const MARKS = {
  income: "bg-[#3987e5]",
  open: "border-2 border-[#3987e5]",
  expenses: "bg-[#d95926]",
};
const SERIES = [
  { key: "income", label: "Omzet" },
  { key: "open", label: "Openstaand" },
  { key: "expenses", label: "Uitgaven" },
] as const;

const STEPS = [
  { by: -1, label: "cashflow.previousMonth", icon: ChevronLeft },
  { by: 1, label: "cashflow.nextMonth", icon: ChevronRight },
];

const shortMonth = (month: string) =>
  new Date(`${month}-01T12:00:00Z`).toLocaleDateString("nl-NL", { month: "short", timeZone: "UTC" });

const describeMonth = (entry: MonthFigures) =>
  [formatMonth(entry.month), ...SERIES.map(({ key, label }) => `${t(label)} ${formatEuro(entry[key])}`)].join(", ");

function MonthTable({ months }: { months: MonthFigures[] }) {
  const total = (key: "income" | "open" | "expenses") => months.reduce((sum, entry) => sum + entry[key], 0);
  const cell = "py-2 pl-2 max-[22.4rem]:pl-1.5 text-right whitespace-nowrap tabular-nums sm:pl-3";
  return (
    <div role="group" aria-label={t("cashflow.chartTitle")} tabIndex={0} className={cn("overflow-x-auto rounded-md", FOCUS)}>
      <table className="w-full text-fin-meta max-[22.4rem]:text-xs sm:text-sm">
        <caption className="sr-only">{t("cashflow.chartTitle")}</caption>
        <thead>
          <tr className="border-b border-fin-hairline text-fin-muted">
            <th scope="col" className="py-2 text-left font-medium">{t("cashflow.month")}</th>
            {SERIES.map(({ key, label }) => (
              <th key={key} scope="col" className="py-2 pl-2 text-right font-medium max-[22.4rem]:pl-1.5 sm:pl-3">{t(label)}</th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-fin-divider">
          {months.map((entry) => (
            <tr key={entry.month}>
              <th scope="row" className="py-2 text-left font-normal">{shortMonth(entry.month)}</th>
              {SERIES.map(({ key }) => (
                <td key={key} className={cell}>{formatEuro(entry[key])}</td>
              ))}
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="border-t border-fin-dash font-semibold">
            <th scope="row" className="py-2 text-left font-semibold">{t("Totaal")}</th>
            {SERIES.map(({ key }) => (
              <td key={key} className={cell}>{formatEuro(total(key))}</td>
            ))}
          </tr>
        </tfoot>
      </table>
    </div>
  );
}

/** Money in and out per month. Pointing at, tapping or focusing a month puts its amounts above the chart. */
export function MonthChart({ months, currentMonth, isNet }: {
  months: MonthFigures[];
  currentMonth: string;
  /** Btw was charged this year, and what was charged is shown without it. */
  isNet: boolean;
}) {
  const start = monthToShow(months, currentMonth);
  const [chosen, setChosen] = useState(start);
  const [asTable, setAsTable] = useState(false);
  const columns = useRef<(HTMLButtonElement | null)[]>([]);
  const ticks = axisTicks(Math.max(...months.map((entry) => Math.max(entry.income + entry.open, entry.expenses))));
  const top = ticks[ticks.length - 1] || 1;
  const share = (value: number) => `${(value / top) * 100}%`;
  const shown = months[chosen];

  /** A column is narrow on a phone, so a finger may also slide along the chart to the right month. */
  function showMonthAt(event: PointerEvent<HTMLElement>) {
    const { left, width } = event.currentTarget.getBoundingClientRect();
    const index = Math.floor(((event.clientX - left) / width) * months.length);
    if (months[index]) setChosen(index);
  }

  function onKeyDown(event: KeyboardEvent) {
    const target = { ArrowRight: chosen + 1, ArrowLeft: chosen - 1, Home: 0, End: months.length - 1 }[event.key];
    if (target === undefined || !months[target]) return;
    event.preventDefault();
    columns.current[target]?.focus();
  }

  return (
    <section aria-labelledby="month-chart" className={cn(CARD, "space-y-4 p-4 sm:p-5")}>
      <div className="flex items-center justify-between gap-3">
        <h2 id="month-chart" className={SECTION_TITLE}>
          {t("cashflow.chartTitle")}
        </h2>
        <button type="button" aria-pressed={asTable} onClick={() => setAsTable(!asTable)} className={cn(TEXT_BUTTON, "-my-2 -mr-2")}>
          {t(asTable ? "cashflow.showChart" : "cashflow.showTable")}
        </button>
      </div>
      {asTable ? (
        <MonthTable months={months} />
      ) : (
        <>
          <div aria-live="polite" className="space-y-1">
            <div className="flex items-center justify-between">
              <p className="text-fin-body font-semibold text-fin-fg first-letter:uppercase">{formatMonth(shown.month)}</p>
              {/* The columns are narrower than a fingertip on a phone. */}
              <div className="-mr-3 flex sm:hidden">
                {STEPS.map(({ by, label, icon: Icon }) => (
                  <button
                    key={by}
                    type="button"
                    aria-label={t(label)}
                    disabled={!months[chosen + by]}
                    onClick={() => setChosen(chosen + by)}
                    className={cn("flex size-11 items-center justify-center rounded-full text-fin-subtle disabled:text-fin-ring", FOCUS)}
                  >
                    <Icon className="size-[18px]" aria-hidden="true" />
                  </button>
                ))}
              </div>
            </div>
            <dl className="grid grid-cols-[1fr_auto_1fr] gap-x-2 max-[19rem]:grid-cols-1 min-[22.5rem]:grid-cols-3 sm:flex sm:gap-x-8">
              {SERIES.map(({ key, label }) => (
                <div key={key} className="min-w-0">
                  <dt className="flex items-center gap-1.5 text-fin-meta font-medium text-fin-muted">
                    <span className={cn("size-2.5 shrink-0 rounded-[3px]", MARKS[key])} aria-hidden="true" />
                    {t(label)}
                  </dt>
                  <dd className="fin-num text-sm wrap-anywhere text-fin-fg sm:text-base">{formatEuro(shown[key])}</dd>
                </div>
              ))}
            </dl>
          </div>
          <div className="flex">
            <div aria-hidden="true" className="relative mr-2 h-44 w-9 shrink-0 text-right text-xs text-fin-subtle tabular-nums sm:w-11">
              {ticks.map((tick) => (
                <span key={tick} className="absolute right-0 translate-y-1/2" style={{ bottom: share(tick) }}>
                  {formatWhole(tick)}
                </span>
              ))}
            </div>
            <div className="relative min-w-0 flex-1">
              <div aria-hidden="true" className="absolute inset-x-0 top-0 h-44">
                {ticks.map((tick) => (
                  <span key={tick} className={cn("absolute inset-x-0 border-t", tick === 0 ? "border-fin-cursor" : "border-fin-grid")} style={{ bottom: share(tick) }} />
                ))}
              </div>
              <div onPointerDown={showMonthAt} onPointerMove={showMonthAt} className="relative cursor-pointer touch-pan-y select-none">
                <div role="group" aria-label={t("cashflow.chartTitle")} onKeyDown={onKeyDown} className="grid grid-cols-12">
                  {months.map((entry, index) => (
                    <button
                      key={entry.month}
                      ref={(element) => {
                        columns.current[index] = element;
                      }}
                      type="button"
                      tabIndex={index === chosen ? 0 : -1}
                      aria-pressed={index === chosen}
                      aria-label={describeMonth(entry)}
                      onFocus={() => setChosen(index)}
                      onClick={() => setChosen(index)}
                      className={cn(
                        "flex h-44 min-w-0 cursor-pointer items-end justify-center gap-0.5 rounded-t-md px-0.5 outline-none focus-visible:ring-2 focus-visible:ring-fin-accent focus-visible:ring-inset sm:px-1.5",
                        index === chosen && "bg-fin-raised",
                      )}
                    >
                      <span className="flex h-full max-w-6 min-w-0 flex-1 flex-col justify-end gap-0.5">
                        {entry.open > 0 && <span className={cn("rounded-t", MARKS.open)} style={{ height: share(entry.open) }} />}
                        {entry.income > 0 && (
                          <span className={cn(MARKS.income, entry.open === 0 && "rounded-t")} style={{ height: share(entry.income) }} />
                        )}
                      </span>
                      <span className="flex h-full max-w-6 min-w-0 flex-1 flex-col justify-end">
                        {entry.expenses > 0 && <span className={cn("rounded-t", MARKS.expenses)} style={{ height: share(entry.expenses) }} />}
                      </span>
                    </button>
                  ))}
                </div>
                <div aria-hidden="true" className="grid grid-cols-12 text-center text-xs sm:text-fin-meta">
                  {months.map((entry, index) => (
                    <span
                      key={entry.month}
                      className={cn(
                        "flex min-h-8 items-center justify-center rounded-b-md",
                        index === chosen && "bg-fin-raised",
                        entry.month === currentMonth ? "font-semibold text-fin-fg" : "text-fin-subtle",
                      )}
                    >
                      <span className="sm:hidden">{shortMonth(entry.month).slice(0, 1).toUpperCase()}</span>
                      <span className="max-sm:hidden">{shortMonth(entry.month)}</span>
                    </span>
                  ))}
                </div>
              </div>
            </div>
          </div>
        </>
      )}
      {isNet && <p className="text-fin-meta font-medium text-fin-muted">{t("cashflow.chartIsNet")}</p>}
    </section>
  );
}
