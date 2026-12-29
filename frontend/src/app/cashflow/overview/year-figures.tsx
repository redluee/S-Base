import Link from "next/link";
import type { CashflowDashboardStats } from "@/lib/api";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatCount, formatEuro } from "../cashflow-format";
import { paidIn } from "../invoices/invoice-utils";
import { CARD, FOCUS } from "../styles";

function Figure({ label, value, note, href }: { label: string; value: string; note: string; href?: string }) {
  const content = (
    <>
      <span className="block text-sm text-muted-foreground">{label}</span>
      <span className="mt-1 block text-2xl font-semibold text-foreground">{value}</span>
      <span className="mt-1 block text-[0.8125rem] text-muted-foreground">{note}</span>
    </>
  );
  if (!href) return <div className={cn(CARD, "p-4")}>{content}</div>;
  return (
    <Link href={href} className={cn(CARD, "block p-4 transition-colors hover:bg-secondary/60", FOCUS)}>
      {content}
    </Link>
  );
}

/** What came in, went out and was left over in the chosen year. */
export function YearFigures({ year, stats }: { year: number; stats: CashflowDashboardStats }) {
  const paidCount = stats.statusTotals.find((entry) => entry.status === "paid")?.count ?? 0;
  const expenseCount = stats.monthlyExpenses.reduce((sum, entry) => sum + entry.count, 0);
  return (
    <div className="grid gap-3 sm:grid-cols-3">
      <Figure
        label={t("Omzet")}
        value={formatEuro(stats.totalPaid12m)}
        note={formatCount("cashflow.paidInvoiceCount", paidCount)}
        href={`/cashflow/invoices?year=${paidIn(year)}&status=paid`}
      />
      <Figure
        label={t("Uitgaven")}
        value={formatEuro(stats.totalExpenses12m)}
        note={formatCount("cashflow.expenseCount", expenseCount)}
        href={`/cashflow/expenses?year=${year}`}
      />
      <Figure label={t("Netto resultaat")} value={formatEuro(stats.netProfit12m)} note={t("Omzet minus uitgaven")} />
    </div>
  );
}
