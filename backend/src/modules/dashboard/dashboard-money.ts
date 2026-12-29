import { today } from "../../shared/dates";
import type { DashboardCashflow, DashboardFinance } from "../../types/dashboard";
import type { CashflowService } from "../cashflow";
import type { FinanceService } from "../finance";
import { addDays, lastMonths } from "./dashboard-dates";

export const DASHBOARD_BALANCE_DAYS = 30;
export const DASHBOARD_CASHFLOW_MONTHS = 12;

export class DashboardMoney {
  constructor(
    private readonly financeService: FinanceService,
    private readonly cashflowService: CashflowService,
  ) {}

  finance(userId: number, now: Date): DashboardFinance {
    const day = today(now);
    const report = this.financeService.budget.dashboard(userId, "custom", day, addDays(day, -DASHBOARD_BALANCE_DAYS));
    return {
      totalCents: report.end.totalCents,
      changeCents: report.comparison.changeCents,
      history: report.history.flatMap((point) => (point.totalCents === null ? [] : [point.totalCents])),
      budget: report.budget && {
        limitCents: report.budget.limitCents,
        spendingCents: report.budget.spendingCents,
        remainingCents: report.budget.remainingCents,
      },
    };
  }

  cashflow(userId: number, now: Date): DashboardCashflow {
    const stats = this.cashflowService.dashboard.getStats(userId);
    const paid = new Map(stats.monthlyIncome.map((entry) => [entry.month, entry.paid]));
    return {
      openTotal: stats.open.total,
      openCount: stats.open.count,
      overdueCount: stats.open.overdueCount,
      paidTotal: stats.totalPaid12m,
      months: lastMonths(today(now), DASHBOARD_CASHFLOW_MONTHS).map((month) => ({
        month,
        paid: paid.get(month) ?? 0,
      })),
    };
  }
}
