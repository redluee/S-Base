import { ArrowDownRight, ArrowUpRight, CalendarClock, Hourglass, PiggyBank } from "lucide-react";
import type { CashflowDashboardStats } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { AnimatedEuro } from "../animated-euro";
import { formatCount } from "../cashflow-format";
import type { Look } from "../hues";
import { paidIn } from "../invoices/invoice-utils";
import { Stat, StatLabel } from "../stat-panel";

const RESULT: Look = { icon: PiggyBank, hue: "green" };
const PLANNED: Look = { icon: CalendarClock, hue: "cyan" };

/**
 * What was left over in the chosen year, the amounts that make it, and what still has to come in: all in one card. Of a
 * year to come it is what is planned, and next to it only what is there already.
 */
export function YearPanel({ year, currentYear, stats }: { year: number; currentYear: number; stats: CashflowDashboardStats }) {
  const countOf = (status: string) => stats.statusTotals.find((entry) => entry.status === status)?.count ?? 0;
  const expenseCount = stats.monthlyExpenses.reduce((sum, entry) => sum + entry.count, 0);
  const { open, totalPlanned, plannedCount } = stats;
  const isFuture = year > currentYear;
  const drafts = countOf("draft");
  // A draft without a date is not planned yet, so its amount is not in here either.
  const plannedNote = plannedCount === drafts ? formatCount("cashflow.draftCount", drafts) : t("cashflow.draftsOf", { count: String(plannedCount), all: String(drafts) });
  const hasPlans = plannedCount > 0 && !isFuture;
  const hasIncome = stats.totalPaid12m !== 0 || !isFuture;
  const hasExpenses = expenseCount > 0 || !isFuture;
  const columns = [hasIncome, hasExpenses, !isFuture, hasPlans].filter(Boolean).length;
  return (
    <div className="relative flex flex-col gap-3 overflow-hidden rounded-fin-card bg-fin-budget p-2 sm:p-3 xl:flex-row xl:items-center xl:gap-6">
      {/* The one large shape of cashflow, as on the cards of finance. */}
      <span aria-hidden="true" className="absolute -top-24 -right-16 size-64 rounded-full bg-fin-accent opacity-10 xl:right-auto xl:-left-20" />
      <div className="relative flex shrink-0 flex-col gap-1.5 px-2.5 pt-2.5 max-[22.4rem]:px-1.5 sm:px-3 xl:min-w-60 xl:pb-2.5">
        <StatLabel look={isFuture ? PLANNED : RESULT}>
          <h2>{t(isFuture ? "cashflow.plannedIn" : "cashflow.result", { year: String(year) })}</h2>
        </StatLabel>
        <p className="fin-num text-fin-title text-fin-strong wrap-anywhere">
          <AnimatedEuro amount={isFuture ? totalPlanned : stats.netProfit12m} />
        </p>
        <p className="text-fin-meta font-medium text-fin-budget-note">{isFuture ? plannedNote : t("Omzet minus uitgaven")}</p>
      </div>
      {columns > 0 && (
        <div className={cn("relative grid min-w-0 flex-1 grid-cols-2 gap-1 max-[19rem]:grid-cols-1", columns === 4 ? "lg:grid-cols-4" : "lg:grid-cols-3")}>
          {hasIncome && (
            <Stat
              look={{ icon: ArrowDownRight, hue: "green" }}
              label={t(stats.hasVat ? "cashflow.netTurnover" : "Omzet")}
              amount={stats.totalPaid12m}
              note={formatCount("cashflow.paidCount", countOf("paid"))}
              href={`/cashflow/invoices?year=${paidIn(year)}&status=paid`}
            />
          )}
          {hasExpenses && (
            <Stat
              look={{ icon: ArrowUpRight, hue: "violet" }}
              label={t("Uitgaven")}
              amount={stats.totalExpenses12m}
              note={formatCount("cashflow.expenseCount", expenseCount)}
              href={`/cashflow/expenses?year=${year}`}
            />
          )}
          {!isFuture && (
            <Stat
              look={{ icon: Hourglass, hue: "yellow" }}
              // It is of every year, so next to the figures of another year it says so.
              label={t(year < currentYear ? "cashflow.openNow" : "cashflow.toReceive")}
              amount={open.total}
              note={
                open.overdueCount > 0 ? (
                  <span className="text-fin-danger">{formatCount("cashflow.overdueCount", open.overdueCount)}</span>
                ) : (
                  formatCount("cashflow.invoiceCount", open.count)
                )
              }
              href={`/cashflow/invoices?status=${open.overdueCount > 0 && open.overdueCount === open.count ? "overdue" : "open"}`}
            />
          )}
          {hasPlans && (
            <Stat look={PLANNED} label={t("cashflow.planned")} amount={totalPlanned} note={plannedNote} href={`/cashflow/invoices?status=draft&year=${year}`} />
          )}
        </div>
      )}
    </div>
  );
}
