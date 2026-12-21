import { index, integer, sqliteTable, text, uniqueIndex } from "drizzle-orm/sqlite-core";
import { NOTES_CONTEXTS, NOTES_TYPES } from "../../shared/notes";
import { users } from "./auth";

export const notesItems = sqliteTable(
  "notes_items",
  {
    id: text("id").primaryKey(),
    userId: integer("user_id")
      .notNull()
      .references(() => users.userId, { onDelete: "cascade" }),
    type: text("type", { enum: NOTES_TYPES }).notNull(),
    revision: integer("revision").notNull(),
    seq: integer("seq").notNull(),
    context: text("context", { enum: NOTES_CONTEXTS }),
    subcategory: text("subcategory"),
    private: integer("private", { mode: "boolean" }).notNull().default(false),
    conflict: integer("conflict", { mode: "boolean" }).notNull().default(false),
    archivedAt: integer("archived_at"),
    deletedAt: integer("deleted_at"),
    createdAt: integer("created_at").notNull(),
    updatedAt: integer("updated_at").notNull(),
    data: text("data").notNull(),
  },
  (table) => [
    index("notes_items_user_seq").on(table.userId, table.seq),
    index("notes_items_user_type").on(table.userId, table.type),
  ],
);

export const notesVersions = sqliteTable(
  "notes_versions",
  {
    id: integer("id").primaryKey({ autoIncrement: true }),
    itemId: text("item_id")
      .notNull()
      .references(() => notesItems.id, { onDelete: "cascade" }),
    userId: integer("user_id")
      .notNull()
      .references(() => users.userId, { onDelete: "cascade" }),
    revision: integer("revision").notNull(),
    baseRevision: integer("base_revision").notNull(),
    deviceId: text("device_id").notNull(),
    conflict: integer("conflict", { mode: "boolean" }).notNull().default(false),
    snapshot: text("snapshot").notNull(),
    createdAt: integer("created_at").notNull(),
  },
  (table) => [uniqueIndex("notes_versions_item_revision").on(table.itemId, table.revision)],
);

export const notesChanges = sqliteTable("notes_changes", {
  seq: integer("seq").primaryKey({ autoIncrement: true }),
  userId: integer("user_id")
    .notNull()
    .references(() => users.userId, { onDelete: "cascade" }),
  itemId: text("item_id").notNull(),
  createdAt: integer("created_at").notNull(),
});

export const notesFiles = sqliteTable(
  "notes_files",
  {
    id: integer("id").primaryKey({ autoIncrement: true }),
    userId: integer("user_id")
      .notNull()
      .references(() => users.userId, { onDelete: "cascade" }),
    hash: text("hash").notNull(),
    url: text("url").notNull(),
    name: text("name"),
    mime: text("mime"),
    size: integer("size").notNull(),
    createdAt: integer("created_at").notNull(),
  },
  (table) => [uniqueIndex("notes_files_user_hash").on(table.userId, table.hash)],
);

export const notesImportSources = sqliteTable(
  "notes_import_sources",
  {
    id: integer("id").primaryKey({ autoIncrement: true }),
    userId: integer("user_id")
      .notNull()
      .references(() => users.userId, { onDelete: "cascade" }),
    source: text("source", { enum: ["gsd", "obsidian"] }).notNull(),
    sourceId: text("source_id").notNull(),
    itemId: text("item_id").notNull(),
    importedRevision: integer("imported_revision"),
    createdAt: integer("created_at").notNull(),
  },
  (table) => [uniqueIndex("notes_import_sources_key").on(table.userId, table.source, table.sourceId)],
);
