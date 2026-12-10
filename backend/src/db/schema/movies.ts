import { check, index, integer, sqliteTable, text, uniqueIndex } from "drizzle-orm/sqlite-core";
import { sql } from "drizzle-orm";
import { users } from "./auth";

export const movieEntries = sqliteTable(
  "movie_entries",
  {
    id: integer("id").primaryKey({ autoIncrement: true }),
    userId: integer("user_id")
      .notNull()
      .references(() => users.userId, { onDelete: "cascade" }),
    tconst: text("tconst").notNull(),
    title: text("title").notNull(),
    year: integer("year"),
    rating: integer("rating"),
    onWatchlist: integer("on_watchlist", { mode: "boolean" }).notNull().default(false),
    watchlistAddedAt: integer("watchlist_added_at"),
    dismissedAt: integer("dismissed_at"),
    favouriteAt: integer("favourite_at"),
    createdAt: integer("created_at").notNull(),
    updatedAt: integer("updated_at").notNull(),
  },
  (table) => [
    uniqueIndex("movie_entries_user_tconst").on(table.userId, table.tconst),
    index("movie_entries_user").on(table.userId),
    check("movie_entries_rating", sql`${table.rating} IS NULL OR ${table.rating} BETWEEN 1 AND 5`),
    check("movie_entries_on_watchlist", sql`${table.onWatchlist} IN (0, 1)`),
  ],
);

export const movieWatches = sqliteTable(
  "movie_watches",
  {
    id: integer("id").primaryKey({ autoIncrement: true }),
    entryId: integer("entry_id")
      .notNull()
      .references(() => movieEntries.id, { onDelete: "cascade" }),
    watchedOn: text("watched_on"),
    note: text("note"),
    createdAt: integer("created_at").notNull(),
  },
  (table) => [
    index("movie_watches_entry").on(table.entryId),
    check("movie_watches_note", sql`${table.note} IS NULL OR length(${table.note}) <= 500`),
  ],
);
