import { describe, expect, it } from "bun:test";
import { Database } from "bun:sqlite";
import { cp, mkdtemp, readdir, rm } from "fs/promises";
import { tmpdir } from "os";
import { join } from "path";
import { untrackedLegacyDatabase } from "./legacy-fixture";
import { LEGACY_BASELINE_END, MIGRATIONS_DIR, runMigrations } from "./migrate";

const recorded = (sqlite: Database) =>
  sqlite
    .query<{ name: string }, []>("SELECT name FROM _migrations ORDER BY name")
    .all()
    .map((r) => r.name);

describe("runMigrations", () => {
  it("applies every migration once on a fresh database and nothing on a second run", async () => {
    const sqlite = new Database(":memory:");
    const first = await runMigrations(sqlite);
    expect(first.applied.length + first.skipped.length).toBe(first.total);
    expect(recorded(sqlite)).toHaveLength(first.total);
    expect((await runMigrations(sqlite)).applied).toEqual([]);
    sqlite.close();
  });

  it("baselines an untracked legacy database and applies only newer migrations", async () => {
    const sqlite = await untrackedLegacyDatabase();
    const usersBefore = sqlite.query("SELECT * FROM users").all();

    const result = await runMigrations(sqlite);
    expect(result.baselined).toBeGreaterThan(0);
    expect(result.applied.length).toBeGreaterThan(0);
    expect(result.applied.every((file) => file > LEGACY_BASELINE_END)).toBe(true);
    expect(recorded(sqlite)).toHaveLength(result.total);
    expect(sqlite.query("SELECT * FROM users").all()).toEqual(usersBefore);
    sqlite.close();
  });

  it("keeps recipe ingredients when their quantity becomes nullable", async () => {
    const before = await mkdtemp(join(tmpdir(), "sbase-migrations-"));
    const sqlite = new Database(":memory:");
    try {
      const files = (await readdir(MIGRATIONS_DIR)).filter((file) => file.endsWith(".sql") && file < "0065");
      for (const file of files) await cp(join(MIGRATIONS_DIR, file), join(before, file));
      await runMigrations(sqlite, before);
      sqlite.exec(`
        PRAGMA foreign_keys = ON;
        INSERT INTO recipes (recipe_id, name) VALUES (1, 'Sample');
        INSERT INTO ingredients (ingredient_id, name) VALUES (1, 'Zout'), (2, 'Bloem');
        INSERT INTO recipe_ingredients (recipe_id, ingredient_id, quantity, unit, sort_order, is_optional)
          VALUES (1, 1, 1, 'pinch', 1, 1), (1, 2, 250, 'g', 0, 0);
      `);
      const rows = () => sqlite.query("SELECT * FROM recipe_ingredients ORDER BY ingredient_id").all();
      const existing = rows();

      await runMigrations(sqlite);

      expect(existing).toHaveLength(2);
      expect(rows()).toEqual(existing);
      sqlite.run("UPDATE recipe_ingredients SET quantity = NULL WHERE ingredient_id = 1");
      sqlite.run("DELETE FROM recipes WHERE recipe_id = 1");
      expect(rows()).toEqual([]);
    } finally {
      sqlite.close();
      await rm(before, { recursive: true, force: true });
    }
  });

  it("drops the notes tables, module and permissions while keeping everything else", async () => {
    const before = await mkdtemp(join(tmpdir(), "sbase-migrations-"));
    const sqlite = new Database(":memory:");
    try {
      const files = (await readdir(MIGRATIONS_DIR)).filter((file) => file.endsWith(".sql") && file < "0062");
      for (const file of files) await cp(join(MIGRATIONS_DIR, file), join(before, file));
      await runMigrations(sqlite, before);
      sqlite.exec(`
        PRAGMA foreign_keys = ON;
        INSERT INTO users (user_id, username, pswd_hash) VALUES (1, 'sample', 'hash');
        INSERT OR IGNORE INTO modules (module_name, module_alias) VALUES ('notes', 'Sample notes'), ('todo', 'Sample todo');
        INSERT INTO usermodulepermissions (user_id, module_id)
          SELECT 1, module_id FROM modules WHERE module_name IN ('notes', 'todo');
        INSERT INTO notes_items (id, user_id, type, revision, seq, created_at, updated_at, data)
          VALUES ('n1', 1, 'entry', 1, 1, 0, 0, '{}');
        INSERT INTO notes_versions (item_id, user_id, revision, base_revision, device_id, snapshot, created_at)
          VALUES ('n1', 1, 1, 0, 'd1', '{}', 0);
        INSERT INTO notes_fts (item_id, user_id, title, body) VALUES ('n1', 1, 'title', 'body');
      `);

      await runMigrations(sqlite);

      expect(sqlite.query("SELECT name FROM sqlite_master WHERE name LIKE 'notes%'").all()).toEqual([]);
      const granted = sqlite
        .query("SELECT module_name AS name FROM usermodulepermissions JOIN modules USING (module_id) WHERE user_id = 1")
        .all();
      expect(granted).toEqual([{ name: "todo" }]);
      expect(sqlite.query("SELECT module_name FROM modules WHERE module_name = 'notes'").all()).toEqual([]);
      expect(sqlite.query("SELECT username FROM users WHERE user_id = 1").all()).toEqual([{ username: "sample" }]);
      expect(sqlite.query("PRAGMA foreign_key_check").all()).toEqual([]);
    } finally {
      sqlite.close();
      await rm(before, { recursive: true, force: true });
    }
  });
});
