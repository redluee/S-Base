import type { DashboardGlances } from "@backend/types/dashboard";
import { t } from "@/lib/lang";
import type { ModuleId } from "@/lib/modules";

const SHOW_AND_GROW_NOTICE_DAYS = 7;

export interface Signal {
  module: ModuleId;
  text: string;
  urgent: boolean;
}

/** "dashboard.x.one" for exactly one, otherwise "dashboard.x.many" with the count filled in. */
export function plural(key: string, count: number): string {
  return t(`${key}.${count === 1 ? "one" : "many"}`, { count: String(count) });
}

/** The few things worth mentioning under the greeting; urgent ones first. */
export function signalsFrom({ todo, cashflow, minor, minecraft, photos }: DashboardGlances): Signal[] {
  const signals: Signal[] = [];
  const add = (module: ModuleId, text: string, urgent: boolean) => signals.push({ module, text, urgent });

  if (todo && todo.overdue > 0) add("todo", plural("dashboard.signal.tasksOverdue", todo.overdue), true);
  if (cashflow && cashflow.overdueCount > 0) {
    add("cashflow", plural("dashboard.signal.invoicesOverdue", cashflow.overdueCount), true);
  }
  if (cashflow?.korLevel === "over") add("cashflow", t("dashboard.signal.korOver"), true);
  if (todo && todo.today > 0) add("todo", plural("dashboard.signal.tasksToday", todo.today), false);

  if (cashflow?.korLevel === "near") add("cashflow", t("dashboard.signal.korNear"), false);

  const days = minor?.daysUntilShowAndGrow;
  if (days != null && days >= 0 && days <= SHOW_AND_GROW_NOTICE_DAYS) {
    add("minor", days === 0 ? t("dashboard.signal.showAndGrowToday") : plural("dashboard.signal.showAndGrow", days), false);
  }
  const players = minecraft?.servers.reduce((sum, server) => sum + server.players, 0) ?? 0;
  if (players > 0) add("minecraft", plural("dashboard.signal.players", players), false);
  if (photos && photos.suggestions > 0) add("photos", plural("dashboard.signal.moments", photos.suggestions), false);
  return signals;
}
