import type { CashflowDashboardStats } from "@/lib/api";

/** The years to step through. One in the future is only among them once there is something in it, or while it is in view. */
export function yearRange(
  { firstRecordYear, lastRecordYear }: Pick<CashflowDashboardStats, "firstRecordYear" | "lastRecordYear">,
  shown: number,
  currentYear: number,
): { first: number; last: number } {
  return { first: Math.min(firstRecordYear, shown), last: Math.max(currentYear, lastRecordYear, shown) };
}
