"use client";

import { today } from "@backend/shared/dates";
import { FileText, Plus, Receipt } from "lucide-react";
import { useRouter } from "next/navigation";
import { useOptimistic, useTransition } from "react";
import { ActionErrorScope } from "@/components/ui/action-error";
import { ButtonLink } from "@/components/ui/button-link";
import type { CashflowDashboardStats, CashflowInvoiceSummary } from "@/lib/api";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { useServerState } from "@/lib/use-server-state";
import { cn } from "@/lib/utils";
import { EmptyState } from "./empty-state";
import { useInvoiceActions } from "./invoices/use-invoice-actions";
import { MonthChart } from "./overview/month-chart";
import { monthFigures } from "./overview/month-figures";
import { ToReceive } from "./overview/to-receive";
import { YearFigures } from "./overview/year-figures";
import { YearStepper } from "./overview/year-stepper";
import { PageHeader } from "./page-header";
import { PAGE, PRIMARY_BUTTON, SECONDARY_BUTTON } from "./styles";

export function OverviewClient({ year, stats, invoices: initialInvoices }: {
  year: number;
  stats: CashflowDashboardStats;
  invoices: CashflowInvoiceSummary[];
}) {
  const router = useRouter();
  const actionError = useActionError();
  const [invoices, setInvoices] = useServerState(initialInvoices);
  // Keeps the figures of the year before in view until the new ones are there.
  const [loading, startLoading] = useTransition();
  const [chosenYear, setChosenYear] = useOptimistic(year);
  const { actions, windows } = useInvoiceActions({
    report: actionError.report,
    onChange: ({ id, status, datePaid }) =>
      setInvoices((current) => current.map((inv) => (inv.id === id ? { ...inv, status, datePaid } : inv))),
    onRemoved: (id) => setInvoices((current) => current.filter((inv) => inv.id !== id)),
  });

  const currentMonth = today().slice(0, 7);
  const currentYear = Number(currentMonth.slice(0, 4));
  const nothingYet = invoices.length === 0 && stats.totalExpenses12m === 0 && stats.firstRecordYear >= currentYear;

  function showYear(next: number) {
    startLoading(() => {
      setChosenYear(next);
      router.replace(next === currentYear ? "/cashflow" : `/cashflow?year=${next}`, { scroll: false });
    });
  }

  return (
    <ActionErrorScope state={actionError} className={PAGE}>
      {windows}
      <PageHeader title={t("Cashflow")}>
        <ButtonLink href="/cashflow/expenses?new=1" variant="outline" className={SECONDARY_BUTTON}>
          <Receipt aria-hidden="true" />
          {t("Nieuwe uitgave")}
        </ButtonLink>
        <ButtonLink href="/cashflow/invoices/new" className={PRIMARY_BUTTON}>
          <Plus aria-hidden="true" />
          {t("Nieuwe factuur")}
        </ButtonLink>
      </PageHeader>

      {nothingYet ? (
        <EmptyState icon={FileText} title={t("cashflow.welcomeTitle")} text={t("cashflow.welcomeText")}>
          <ButtonLink href="/cashflow/trade-names?new=1" variant="outline" className={SECONDARY_BUTTON}>
            {t("Nieuwe handelsnaam")}
          </ButtonLink>
          <ButtonLink href="/cashflow/clients?new=1" variant="outline" className={SECONDARY_BUTTON}>
            {t("Nieuwe klant")}
          </ButtonLink>
        </EmptyState>
      ) : (
        <>
          <ToReceive invoices={invoices} actions={actions} />
          <section aria-label={t("cashflow.yearFigures", { year: String(year) })} className="space-y-3">
            <div className="flex items-center justify-between gap-3">
              <h2 className="text-base font-medium text-foreground">{t("cashflow.yearFigures", { year: String(year) })}</h2>
              <YearStepper
                year={chosenYear}
                first={Math.min(stats.firstRecordYear, chosenYear)}
                last={Math.max(currentYear + 1, chosenYear)}
                onChange={showYear}
              />
            </div>
            <div aria-busy={loading} className={cn("space-y-3 transition-opacity", loading && "opacity-50")}>
              <YearFigures year={year} stats={stats} />
              <MonthChart key={year} months={monthFigures(year, stats)} currentMonth={currentMonth} />
            </div>
          </section>
        </>
      )}
    </ActionErrorScope>
  );
}
