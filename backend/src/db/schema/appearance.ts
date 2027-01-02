import { integer, sqliteTable, text } from "drizzle-orm/sqlite-core";
import type { Appearance, ThemeChoice } from "../../shared/appearance";
import { users } from "./auth";

export const userAppearance = sqliteTable("user_appearance", {
  userId: integer("user_id")
    .primaryKey()
    .references(() => users.userId, { onDelete: "cascade" }),
  theme: text("theme").$type<ThemeChoice>().notNull(),
  accents: text("accents", { mode: "json" }).$type<Appearance["accents"]>().notNull(),
});
