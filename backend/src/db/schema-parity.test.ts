import { Database } from "bun:sqlite";
import { describe, expect, it } from "bun:test";
import { is } from "drizzle-orm";
import { getTableConfig, SQLiteTable } from "drizzle-orm/sqlite-core";
import { runMigrations } from "./migrate";
import * as schema from "./schema";

const tables = Object.values(schema).flatMap((value) => (is(value, SQLiteTable) ? [getTableConfig(value)] : []));

const RETIRED_COLUMNS: Record<string, string[]> = { finance_accounts: ["icon"] };

const database = new Database(":memory:");
await runMigrations(database);

function columnsInDatabase(table: string) {
  return database
    .query<{ name: string; notnull: number; pk: number }, []>(`PRAGMA table_info("${table}")`)
    .all()
    .filter(({ name }) => !RETIRED_COLUMNS[table]?.includes(name))
    .map(({ name, notnull, pk }) => ({ name, notNull: notnull === 1 || pk > 0 }))
    .sort((a, b) => a.name.localeCompare(b.name));
}

function indexesInDatabase(table: string) {
  return database
    .query<{ name: string }, []>(`PRAGMA index_list("${table}")`)
    .all()
    .map((index) => index.name);
}

describe("the schema files describe the migrated database", () => {
  it("knows every table", () => {
    const inDatabase = database
      .query<{ name: string }, []>("SELECT name FROM sqlite_master WHERE type = 'table'")
      .all()
      .map((row) => row.name)
      .filter((name) => !name.startsWith("sqlite_") && name !== "_migrations")
      .sort();
    expect(tables.map((table) => table.name).sort()).toEqual(inDatabase);
  });

  for (const table of tables) {
    it(`matches ${table.name}`, () => {
      const declared = table.columns
        .map((column) => ({ name: column.name, notNull: column.notNull || column.primary }))
        .sort((a, b) => a.name.localeCompare(b.name));
      expect(declared).toEqual(columnsInDatabase(table.name));
      const indexes = indexesInDatabase(table.name);
      for (const index of table.indexes) expect(indexes).toContain(index.config.name);
    });
  }
});
