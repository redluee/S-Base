import { eq } from "drizzle-orm";
import db from "../../db/client";
import { dashboardLayouts } from "../../db/schema";
import { type DashboardLayout, EMPTY_DASHBOARD_LAYOUT } from "../../shared/dashboard";

export class DashboardLayouts {
  get(userId: number): DashboardLayout {
    const row = db.select().from(dashboardLayouts).where(eq(dashboardLayouts.userId, userId)).get();
    return row?.layout ?? EMPTY_DASHBOARD_LAYOUT;
  }

  save(userId: number, layout: DashboardLayout): DashboardLayout {
    return db
      .insert(dashboardLayouts)
      .values({ userId, layout })
      .onConflictDoUpdate({ target: dashboardLayouts.userId, set: { layout } })
      .returning()
      .get().layout;
  }
}
