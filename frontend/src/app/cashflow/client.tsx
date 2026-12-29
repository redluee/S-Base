"use client";

import { today } from "@backend/shared/dates";
import { Plus, ReceiptEuro } from "lucide-react";
import { useRouter } from "next/navigation";
import { useOptimistic, useTransition } from "react";
import { ButtonLink } from "@/components/ui/button-link";
import type { CashflowClient, CashflowDashboardStats, CashflowInvoiceSummary, CashflowKorStatus } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Attention } from "./attention";
import { KOR_PLACE, KorTile } from "./business/kor-card";
import { korMeter } from "./business/kor-meter";
import { formatCount, formatEuro } from "./cashflow-format";
import { SECTIONS } from "./hues";
import { FirstSteps } from "./overview/first-steps";
import { MonthChart } from "./overview/month-chart";
import { monthFigures } from "./overview/month-figures";
import { PlannedInvoices, ToReceive } from "./overview/to-receive";
import { TopClients } from "./overview/top-clients";
import { YearPanel } from "./overview/year-panel";
import { yearRange } from "./overview/year-range";
import { YearStepper } from "./overview/year-stepper";
import { AddButton, PageHeader } from "./page-header";
import { COLUMNS, PAGE, SECONDARY_BUTTON } from "./styles";

/** The limit of the KOR above everything else once it is near, and in red while invoices over it have no btw. */
function KorAttention({ kor, currentYear }: { kor: CashflowKorStatus; currentYear: number }) {
  if (!kor.notice) return null;
  const { level, withoutVat } = kor.notice;
  return (
    // Next to the chart the card about the KOR says the same.
    <div className="xl:hidden">
      {level === "over" ? (
        <Attention href={KOR_PLACE}>{formatCount("cashflow.kor.over", withoutVat.length)}</Attention>
      ) : (
        <Attention level="soon" href={KOR_PLACE}>
          {t("cashflow.kor.near", { amount: formatEuro(korMeter(kor, currentYear).distance) })}
        </Attention>
      )}
    </div>
  );
}

export function OverviewClient({ year, stats, invoices, hasTradeName, clients, kor }: {
  year: number;
  stats: CashflowDashboardStats;
  invoices: CashflowInvoiceSummary[];
  hasTradeName: boolean;
  clients: CashflowClient[];
  kor: CashflowKorStatus;
}) {
  const router = useRouter();
  // Keeps the figures of the year before in view until the new ones are there.
  const [loading, startLoading] = useTransition();
  const [chosenYear, setChosenYear] = useOptimistic(year);

  const currentMonth = today().slice(0, 7);
  const currentYear = Number(currentMonth.slice(0, 4));
  const isFuture = year > currentYear;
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
      <PageHeader
        title={t("Cashflow")}
        look={SECTIONS.overview}
        middle={!nothingYet && <YearStepper year={chosenYear} {...yearRange(stats, chosenYear, currentYear)} onChange={showYear} />}
      >
        <ButtonLink href="/cashflow/expenses?new=1" variant="outline" className={cn(SECONDARY_BUTTON, "relative max-sm:size-11 max-sm:px-0")}>
          <ReceiptEuro className="size-[18px]" aria-hidden="true" />
          {/* The receipt alone looks like the way to the expenses. */}
          <Plus className="absolute top-1.5 right-1.5 size-3.5 rounded-full bg-fin-raised sm:hidden" strokeWidth={3} aria-hidden="true" />
          <span className="max-sm:sr-only">{t("Nieuwe uitgave")}</span>
        </ButtonLink>
        <AddButton label={t("Nieuwe factuur")} href="/cashflow/invoices/new" />
      </PageHeader>

      {nothingYet ? (
        <FirstSteps hasTradeName={hasTradeName} hasClient={clients.length > 0} hasKor={kor.isChosen} />
      ) : (
        <>
          {!isFuture && <KorAttention kor={kor} currentYear={currentYear} />}
          <section aria-label={t("cashflow.yearFigures", { year: String(year) })} aria-busy={loading} className={cn("transition-opacity", loading && "opacity-50")}>
            <YearPanel year={year} currentYear={currentYear} stats={stats} />
          </section>
          <div className={cn(COLUMNS, "xl:grid-cols-[minmax(0,1fr)_minmax(0,24rem)]")}>
            <div className="flex min-w-0 flex-col gap-5 lg:gap-6">
              <div className={cn("transition-opacity", loading && "opacity-50")}>
                <MonthChart key={year} isNet={stats.hasVat} months={monthFigures(year, stats)} currentMonth={currentMonth} />
              </div>
              {isFuture && <PlannedInvoices invoices={invoices} year={year} />}
              <ToReceive invoices={invoices} hidesDrafts={isFuture} />
            </div>
            <div className="flex min-w-0 flex-col gap-5 lg:gap-6">
              {/* Its limit is of this year. */}
              {!isFuture && <KorTile kor={kor} />}
              <TopClients key={year} clients={clients} year={year} />
            </div>
          </div>
        </>
      )}
    </div>
  );
}
