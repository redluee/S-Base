import { integer, sqliteTable, text } from "drizzle-orm/sqlite-core";
import type { DashboardLayout } from "../../shared/dashboard";
import { users } from "./auth";

export const dashboardLayouts = sqliteTable("dashboard_layouts", {
  userId: integer("user_id")
    .primaryKey()
    .references(() => users.userId, { onDelete: "cascade" }),
  layout: text("layout", { mode: "json" }).$type<DashboardLayout>().notNull(),
});
