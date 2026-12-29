"use client";

import { today } from "@backend/shared/dates";
import { Plus, ReceiptEuro } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useOptimistic, useTransition } from "react";
import type { CashflowDashboardStats, CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FirstSteps } from "./overview/first-steps";
import { MonthChart } from "./overview/month-chart";
import { monthFigures } from "./overview/month-figures";
import { ToReceive } from "./overview/to-receive";
import { YearFigures } from "./overview/year-figures";
import { yearRange } from "./overview/year-range";
import { YearStepper } from "./overview/year-stepper";
import { AddButton, PageHeader } from "./page-header";
import { PAGE, ROUND_BUTTON, SECTION_TITLE } from "./styles";

export function OverviewClient({ year, stats, invoices, hasTradeName, hasClient }: {
  year: number;
  stats: CashflowDashboardStats;
  invoices: CashflowInvoiceSummary[];
  hasTradeName: boolean;
  hasClient: boolean;
}) {
  const router = useRouter();
  // Keeps the figures of the year before in view until the new ones are there.
  const [loading, startLoading] = useTransition();
  const [chosenYear, setChosenYear] = useOptimistic(year);

  const currentMonth = today().slice(0, 7);
  const currentYear = Number(currentMonth.slice(0, 4));
  const nothingYet =
    year === currentYear &&
    invoices.length === 0 &&
    stats.totalExpenses12m === 0 &&
    stats.firstRecordYear >= currentYear &&
    stats.lastRecordYear <= currentYear;

  function showYear(next: number) {
    startLoading(() => {
      setChosenYear(next);
      router.replace(next === currentYear ? "/cashflow" : `/cashflow?year=${next}`, { scroll: false });
    });
  }

  return (
    <div className={PAGE}>
      <PageHeader title={t("Cashflow")}>
        <Link href="/cashflow/expenses?new=1" aria-label={t("Nieuwe uitgave")} title={t("Nieuwe uitgave")} className={ROUND_BUTTON}>
          <ReceiptEuro className="size-[18px]" aria-hidden="true" />
          {/* The receipt alone looks like the way to the expenses. */}
          <Plus className="absolute top-1.5 right-1.5 size-3.5 rounded-full bg-fin-surface" strokeWidth={3} aria-hidden="true" />
        </Link>
        <AddButton label={t("Nieuwe factuur")} href="/cashflow/invoices/new" />
      </PageHeader>

      {nothingYet ? (
        <FirstSteps hasTradeName={hasTradeName} hasClient={hasClient} />
      ) : (
        <>
          <ToReceive invoices={invoices} />
          <section aria-label={t("cashflow.yearFigures", { year: String(year) })} className="mt-3 flex flex-col">
            <div className="flex flex-wrap items-center justify-between gap-x-3 px-1">
              <h2 className={SECTION_TITLE}>{t("cashflow.result")}</h2>
              <YearStepper year={chosenYear} {...yearRange(stats, chosenYear, currentYear)} onChange={showYear} />
            </div>
            <div aria-busy={loading} className={cn("flex flex-col gap-3 transition-opacity", loading && "opacity-50")}>
              <YearFigures year={year} stats={stats} />
              <MonthChart key={year} months={monthFigures(year, stats)} currentMonth={currentMonth} />
            </div>
          </section>
        </>
      )}
    </div>
  );
}
