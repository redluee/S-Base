import Link from "next/link";
import type { CashflowDashboardStats } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatCount, formatEuro } from "../cashflow-format";
import { paidIn } from "../invoices/invoice-utils";
import { FOCUS } from "../styles";

function Part({ label, value, note, href }: { label: string; value: string; note: string; href: string }) {
  return (
    <Link href={href} className={cn("flex min-w-0 flex-col gap-0.5 rounded-fin-group bg-fin-surface px-4 py-3 transition-colors hover:bg-fin-raised", FOCUS)}>
      <span className="text-fin-meta font-medium text-fin-muted">{label}</span>
      <span className="fin-num text-base text-fin-fg wrap-anywhere">{value}</span>
      <span className="text-fin-meta font-medium text-fin-muted">{note}</span>
    </Link>
  );
}

/** What was left over in the chosen year, and the two amounts that make it. */
export function YearFigures({ year, stats }: { year: number; stats: CashflowDashboardStats }) {
  const paidCount = stats.statusTotals.find((entry) => entry.status === "paid")?.count ?? 0;
  const expenseCount = stats.monthlyExpenses.reduce((sum, entry) => sum + entry.count, 0);
  return (
    <>
      <div className="flex flex-col gap-1 px-1">
        <p className="fin-num text-fin-figure text-fin-strong wrap-anywhere">{formatEuro(stats.netProfit12m)}</p>
        <p className="text-sm font-medium text-fin-muted">{t(stats.hasVat ? "cashflow.netTurnoverMinusExpenses" : "Omzet minus uitgaven")}</p>
      </div>
      <div className="grid grid-cols-2 gap-2 max-[19rem]:grid-cols-1">
        <Part
          label={t("Omzet")}
          value={formatEuro(stats.totalPaid12m)}
          note={formatCount("cashflow.paidInvoiceCount", paidCount)}
          href={`/cashflow/invoices?year=${paidIn(year)}&status=paid`}
        />
        <Part
          label={t("Uitgaven")}
          value={formatEuro(stats.totalExpenses12m)}
          note={formatCount("cashflow.expenseCount", expenseCount)}
          href={`/cashflow/expenses?year=${year}`}
        />
      </div>
    </>
  );
}
