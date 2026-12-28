import { sql } from "drizzle-orm";
import { check, index, integer, real, sqliteTable, text, uniqueIndex } from "drizzle-orm/sqlite-core";
import {
  COLLECTION_STYLES,
  GROUP_SCHEDULES,
  ITEM_STATUSES,
  LIST_KINDS,
  LIST_PAGE_MAX,
  LIST_PRICE_MAX_CENTS,
  OPTION_VERDICTS,
} from "../../shared/lists";
import { DEFAULT_TODO_ICON, TODO_COLORS, TODO_ICONS } from "../../shared/todo";
import { users } from "./auth";

const inList = (values: readonly string[]) => sql.raw(values.map((value) => `'${value}'`).join(", "));

export const lists = sqliteTable(
  "lists",
  {
    id: text("id").primaryKey(),
    userId: integer("user_id")
      .notNull()
      .references(() => users.userId, { onDelete: "cascade" }),
    kind: text("kind", { enum: LIST_KINDS }).notNull(),
    style: text("style", { enum: COLLECTION_STYLES }),
    name: text("name").notNull(),
    color: text("color", { enum: TODO_COLORS }).notNull(),
    icon: text("icon", { enum: TODO_ICONS }).notNull().default(DEFAULT_TODO_ICON),
    position: real("position").notNull(),
    createdAt: text("created_at").notNull(),
    deletedAt: text("deleted_at"),
  },
  (table) => [
    index("lists_user").on(table.userId, table.deletedAt, table.position),
    check("lists_kind", sql`${table.kind} IN (${inList(LIST_KINDS)})`),
    check(
      "lists_style",
      sql`(${table.kind} = 'collection' AND ${table.style} IN (${inList(COLLECTION_STYLES)})) OR (${table.kind} != 'collection' AND ${table.style} IS NULL)`,
    ),
  ],
);

export const listGroups = sqliteTable(
  "list_groups",
  {
    id: text("id").primaryKey(),
    listId: text("list_id")
      .notNull()
      .references(() => lists.id, { onDelete: "cascade" }),
    name: text("name").notNull(),
    schedule: text("schedule", { enum: GROUP_SCHEDULES }).notNull().default("always"),
    position: real("position").notNull(),
    deletedAt: text("deleted_at"),
  },
  (table) => [
    index("list_groups_list").on(table.listId, table.deletedAt, table.position),
    check("list_groups_schedule", sql`${table.schedule} IN (${inList(GROUP_SCHEDULES)})`),
  ],
);

export const listItems = sqliteTable(
  "list_items",
  {
    id: text("id").primaryKey(),
    listId: text("list_id")
      .notNull()
      .references(() => lists.id, { onDelete: "cascade" }),
    groupId: text("group_id").references(() => listGroups.id, { onDelete: "set null" }),
    title: text("title").notNull(),
    note: text("note").notNull().default(""),
    author: text("author"),
    url: text("url"),
    priceCents: integer("price_cents"),
    priceMaxCents: integer("price_max_cents"),
    page: integer("page"),
    status: text("status", { enum: ITEM_STATUSES }).notNull().default("open"),
    position: real("position").notNull(),
    imageFile: text("image_file"),
    doneAt: text("done_at"),
    createdAt: text("created_at").notNull(),
    deletedAt: text("deleted_at"),
  },
  (table) => [
    index("list_items_list").on(table.listId, table.deletedAt, table.position),
    index("list_items_group").on(table.groupId),
    check("list_items_status", sql`${table.status} IN (${inList(ITEM_STATUSES)})`),
    check(
      "list_items_page",
      sql`${table.page} IS NULL OR (${table.page} >= 1 AND ${table.page} <= ${sql.raw(String(LIST_PAGE_MAX))})`,
    ),
    check(
      "list_items_price",
      sql`(${table.priceCents} IS NULL OR (${table.priceCents} >= 0 AND ${table.priceCents} <= ${sql.raw(String(LIST_PRICE_MAX_CENTS))})) AND (${table.priceMaxCents} IS NULL OR (${table.priceCents} IS NOT NULL AND ${table.priceMaxCents} >= ${table.priceCents} AND ${table.priceMaxCents} <= ${sql.raw(String(LIST_PRICE_MAX_CENTS))}))`,
    ),
  ],
);

export const listOptions = sqliteTable(
  "list_options",
  {
    id: text("id").primaryKey(),
    itemId: text("item_id")
      .notNull()
      .references(() => listItems.id, { onDelete: "cascade" }),
    title: text("title").notNull(),
    note: text("note").notNull().default(""),
    url: text("url"),
    priceCents: integer("price_cents"),
    verdict: text("verdict", { enum: OPTION_VERDICTS }).notNull().default("open"),
    position: real("position").notNull(),
    imageFile: text("image_file"),
    deletedAt: text("deleted_at"),
  },
  (table) => [
    index("list_options_item").on(table.itemId, table.deletedAt, table.position),
    check("list_options_verdict", sql`${table.verdict} IN (${inList(OPTION_VERDICTS)})`),
    check(
      "list_options_price",
      sql`${table.priceCents} IS NULL OR (${table.priceCents} >= 0 AND ${table.priceCents} <= ${sql.raw(String(LIST_PRICE_MAX_CENTS))})`,
    ),
  ],
);

export const listRuns = sqliteTable(
  "list_runs",
  {
    id: text("id").primaryKey(),
    listId: text("list_id")
      .notNull()
      .references(() => lists.id, { onDelete: "cascade" }),
    title: text("title"),
    note: text("note").notNull().default(""),
    startedAt: text("started_at").notNull(),
    finishedAt: text("finished_at"),
    snapshot: text("snapshot"),
    deletedAt: text("deleted_at"),
  },
  (table) => [
    index("list_runs_list").on(table.listId, table.finishedAt),
    uniqueIndex("list_runs_open")
      .on(table.listId)
      .where(sql`${table.finishedAt} IS NULL AND ${table.deletedAt} IS NULL`),
  ],
);

export const listChecks = sqliteTable(
  "list_checks",
  {
    id: integer("id").primaryKey({ autoIncrement: true }),
    runId: text("run_id")
      .notNull()
      .references(() => listRuns.id, { onDelete: "cascade" }),
    itemId: text("item_id")
      .notNull()
      .references(() => listItems.id, { onDelete: "cascade" }),
    day: text("day").notNull().default(""),
    checkedAt: text("checked_at").notNull(),
  },
  (table) => [uniqueIndex("list_checks_unique").on(table.runId, table.itemId, table.day)],
);
