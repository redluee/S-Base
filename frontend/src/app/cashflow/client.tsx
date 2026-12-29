"use client";

import { today } from "@backend/shared/dates";
import { Plus, ReceiptEuro } from "lucide-react";
import { useRouter } from "next/navigation";
import { useOptimistic, useTransition } from "react";
import { ButtonLink } from "@/components/ui/button-link";
import type { CashflowDashboardStats, CashflowInvoiceSummary, CashflowKorStatus } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FirstSteps } from "./overview/first-steps";
import { KorBar } from "./overview/kor-bar";
import { MonthChart } from "./overview/month-chart";
import { monthFigures } from "./overview/month-figures";
import { ToReceive } from "./overview/to-receive";
import { YearFigures } from "./overview/year-figures";
import { yearRange } from "./overview/year-range";
import { YearStepper } from "./overview/year-stepper";
import { AddButton, PageHeader } from "./page-header";
import { PAGE, SECONDARY_BUTTON, SECTION_TITLE } from "./styles";

export function OverviewClient({ year, stats, invoices, hasTradeName, hasClient, korNotice }: {
  year: number;
  stats: CashflowDashboardStats;
  invoices: CashflowInvoiceSummary[];
  hasTradeName: boolean;
  hasClient: boolean;
  korNotice: CashflowKorStatus["notice"];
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
        <ButtonLink href="/cashflow/expenses?new=1" variant="outline" className={cn(SECONDARY_BUTTON, "relative max-sm:size-11 max-sm:px-0")}>
          <ReceiptEuro className="size-[18px]" aria-hidden="true" />
          {/* The receipt alone looks like the way to the expenses. */}
          <Plus className="absolute top-1.5 right-1.5 size-3.5 rounded-full bg-fin-raised sm:hidden" strokeWidth={3} aria-hidden="true" />
          <span className="max-sm:sr-only">{t("Nieuwe uitgave")}</span>
        </ButtonLink>
        <AddButton label={t("Nieuwe factuur")} href="/cashflow/invoices/new" />
      </PageHeader>

      {nothingYet ? (
        <FirstSteps hasTradeName={hasTradeName} hasClient={hasClient} />
      ) : (
        <>
          <KorBar notice={korNotice} />
          <ToReceive invoices={invoices} />
          <section aria-label={t("cashflow.yearFigures", { year: String(year) })} className="mt-3 flex flex-col">
            <div className="flex flex-wrap items-center justify-between gap-x-3 px-1">
              <h2 className={SECTION_TITLE}>{t("cashflow.result")}</h2>
              <YearStepper year={chosenYear} {...yearRange(stats, chosenYear, currentYear)} onChange={showYear} />
            </div>
            <div aria-busy={loading} className={cn("flex flex-col gap-3 transition-opacity", loading && "opacity-50")}>
              <YearFigures year={year} stats={stats} />
              <MonthChart key={year} isNet={stats.hasVat} months={monthFigures(year, stats)} currentMonth={currentMonth} />
            </div>
          </section>
        </>
      )}
    </div>
  );
}
