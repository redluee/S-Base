"use client";

import { ChartColumn, ChevronLeft, ChevronRight, Table2 } from "lucide-react";
import { type CSSProperties, type KeyboardEvent, type PointerEvent, useRef, useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatEuro, formatMonth, formatWhole } from "../cashflow-format";
import { RowIcon } from "../icon-tile";
import { CARD, FOCUS, SECTION_TITLE, TEXT_BUTTON } from "../styles";
import { axisTicks, type MonthFigures, monthToShow } from "./month-figures";

type SeriesKey = "income" | "open" | "planned" | "expenses";
/** The same colours as in the rest of cashflow. What is only planned is an outline: there is no money yet. */
const SERIES: { key: SeriesKey; label: string; mark: string }[] = [
  { key: "income", label: "Omzet", mark: "bg-fin-income-deep" },
  { key: "open", label: "Openstaand", mark: "bg-fin-acct-yellow" },
  { key: "planned", label: "cashflow.planned", mark: "border-2 border-dashed border-fin-acct-cyan bg-fin-acct-cyan/12" },
  { key: "expenses", label: "Uitgaven", mark: "bg-fin-acct-violet" },
];
type Series = (typeof SERIES)[number];
/** On top of each other in one column, from the top down. */
const STACK: SeriesKey[] = ["planned", "open", "income"];
const markOf = (key: SeriesKey) => SERIES.find((series) => series.key === key)?.mark;

const STEPS = [
  { by: -1, label: "cashflow.previousMonth", icon: ChevronLeft },
  { by: 1, label: "cashflow.nextMonth", icon: ChevronRight },
];

/** The months come up one after the other, from January on. */
const growDelay = (index: number): CSSProperties => ({ animationDelay: `${index * 35}ms` });

const shortMonth = (month: string) =>
  new Date(`${month}-01T12:00:00Z`).toLocaleDateString("nl-NL", { month: "short", timeZone: "UTC" });

const describeMonth = (entry: MonthFigures, series: Series[]) =>
  [formatMonth(entry.month), ...series.map(({ key, label }) => `${t(label)} ${formatEuro(entry[key])}`)].join(", ");

function MonthTable({ months, series }: { months: MonthFigures[]; series: Series[] }) {
  const total = (key: SeriesKey) => months.reduce((sum, entry) => sum + entry[key], 0);
  const cell = "py-2 pl-2 max-[22.4rem]:pl-1.5 text-right whitespace-nowrap tabular-nums sm:pl-3";
  return (
    <div role="group" aria-label={t("cashflow.chartTitle")} tabIndex={0} className={cn("overflow-x-auto rounded-md", FOCUS)}>
      <table className={cn("w-full text-fin-meta max-[22.4rem]:text-xs sm:text-sm", series.length > 3 && "max-sm:text-xs")}>
        <caption className="sr-only">{t("cashflow.chartTitle")}</caption>
        <thead>
          <tr className="border-b border-fin-hairline text-fin-muted">
            <th scope="col" className="py-2 text-left font-medium">{t("cashflow.month")}</th>
            {series.map(({ key, label }) => (
              <th key={key} scope="col" className="py-2 pl-2 text-right font-medium max-[22.4rem]:pl-1.5 sm:pl-3">{t(label)}</th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-fin-divider">
          {months.map((entry) => (
            <tr key={entry.month}>
              <th scope="row" className="py-2 text-left font-normal">{shortMonth(entry.month)}</th>
              {series.map(({ key }) => (
                <td key={key} className={cell}>{formatEuro(entry[key])}</td>
              ))}
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="border-t border-fin-dash font-semibold">
            <th scope="row" className="py-2 text-left font-semibold">{t("Totaal")}</th>
            {series.map(({ key }) => (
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
  const series = SERIES.filter(({ key }) => key !== "planned" || months.some((entry) => entry.planned > 0));
  const ticks = axisTicks(Math.max(...months.map((entry) => Math.max(entry.income + entry.open + entry.planned, entry.expenses))));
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
        <RowIcon icon={ChartColumn} hue="green" />
        <h2 id="month-chart" className={cn(SECTION_TITLE, "min-w-0 flex-1")}>
          {t("cashflow.chartTitle")}
        </h2>
        <button type="button" aria-pressed={asTable} onClick={() => setAsTable(!asTable)} className={cn(TEXT_BUTTON, "-my-2 -mr-2")}>
          {asTable ? <ChartColumn className="size-4" aria-hidden="true" /> : <Table2 className="size-4" aria-hidden="true" />}
          {t(asTable ? "cashflow.showChart" : "cashflow.showTable")}
        </button>
      </div>
      {asTable ? (
        <MonthTable months={months} series={series} />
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
            <dl
              className={cn(
                "grid gap-x-2 gap-y-1.5 max-[19rem]:grid-cols-1 sm:flex sm:gap-x-8",
                series.length > 3 ? "grid-cols-2" : "grid-cols-[1fr_auto_1fr] min-[22.5rem]:grid-cols-3",
              )}
            >
              {series.map(({ key, label, mark }) => (
                <div key={key} className="min-w-0">
                  <dt className="flex items-center gap-1.5 text-fin-meta font-medium text-fin-muted">
                    <span className={cn("size-2.5 shrink-0 rounded-[3px]", mark, key === "planned" && "border")} aria-hidden="true" />
                    {t(label)}
                  </dt>
                  <dd className="fin-num text-sm wrap-anywhere text-fin-fg sm:text-base">{formatEuro(shown[key])}</dd>
                </div>
              ))}
            </dl>
          </div>
          <div className="flex">
            <div aria-hidden="true" className="relative mr-2 h-44 lg:h-60 w-9 shrink-0 text-right text-xs text-fin-subtle tabular-nums sm:w-11">
              {ticks.map((tick) => (
                <span key={tick} className="absolute right-0 translate-y-1/2" style={{ bottom: share(tick) }}>
                  {formatWhole(tick)}
                </span>
              ))}
            </div>
            <div className="relative min-w-0 flex-1">
              <div aria-hidden="true" className="absolute inset-x-0 top-0 h-44 lg:h-60">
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
                      aria-label={describeMonth(entry, series)}
                      onFocus={() => setChosen(index)}
                      onClick={() => setChosen(index)}
                      className={cn(
                        "flex h-44 lg:h-60 min-w-0 cursor-pointer items-end justify-center gap-0.5 rounded-t-md px-0.5 outline-none focus-visible:ring-2 focus-visible:ring-fin-accent focus-visible:ring-inset sm:px-1.5",
                        index === chosen && "bg-fin-raised",
                      )}
                    >
                      <span style={growDelay(index)} className="flex h-full max-w-6 min-w-0 flex-1 origin-bottom animate-cf-grow flex-col justify-end gap-0.5">
                        {STACK.filter((key) => entry[key] > 0).map((key, place) => (
                          <span key={key} className={cn(markOf(key), "transition-[height] duration-560 ease-fin-out", place === 0 && "rounded-t")} style={{ height: share(entry[key]) }} />
                        ))}
                      </span>
                      <span style={growDelay(index)} className="flex h-full max-w-6 min-w-0 flex-1 origin-bottom animate-cf-grow flex-col justify-end">
                        {entry.expenses > 0 && <span className={cn("rounded-t", markOf("expenses"))} style={{ height: share(entry.expenses) }} />}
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
