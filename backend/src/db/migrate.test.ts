import { afterEach, beforeEach, describe, expect, it } from "bun:test";
import { Database } from "bun:sqlite";
import { cp, mkdtemp, readdir, rm } from "fs/promises";
import { tmpdir } from "os";
import { join } from "path";
import { untrackedLegacyDatabase } from "./legacy-fixture";
import { LEGACY_BASELINE_END, MIGRATIONS_DIR, runMigrations, splitStatements } from "./migrate";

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

  it("stores template properties without the escapes of the properties file", async () => {
    const before = await mkdtemp(join(tmpdir(), "sbase-migrations-"));
    const sqlite = new Database(":memory:");
    try {
      const files = (await readdir(MIGRATIONS_DIR)).filter((file) => file.endsWith(".sql") && file < "0067");
      for (const file of files) await cp(join(MIGRATIONS_DIR, file), join(before, file));
      await runMigrations(sqlite, before);
      const insert = sqlite.prepare(
        "INSERT INTO mc_templates (name, engine, mcVersion, propertiesJson) VALUES (?, 'vanilla', '1.21.1', ?)",
      );
      const raw = {
        "level-type": "minecraft\\:flat",
        "resource-pack": "https\\://example.com/pack.zip?v\\=2",
        motd: "\\u00A7aHi\\! C\\:\\\\dir",
        pvp: "true",
      };
      insert.run("escaped", JSON.stringify(raw));
      insert.run("plain", JSON.stringify({ motd: 'Say "hi"', "level-type": "minecraft:normal" }));
      insert.run("empty", null);

      await runMigrations(sqlite);

      const stored = sqlite.query<{ json: string | null }, []>("SELECT propertiesJson AS json FROM mc_templates").all();
      expect(stored.map(({ json }) => (json ? JSON.parse(json) : null))).toEqual([
        {
          "level-type": "minecraft:flat",
          "resource-pack": "https://example.com/pack.zip?v=2",
          motd: "\\u00A7aHi! C:\\dir",
          pvp: "true",
        },
        { motd: 'Say "hi"', "level-type": "minecraft:normal" },
        null,
      ]);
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

  describe("with its own migration files", () => {
    let dir: string;
    const migration = (name: string, sql: string) => Bun.write(join(dir, name), sql);
    const names = (sqlite: Database) =>
      sqlite
        .query<{ name: string }, []>("SELECT name FROM sqlite_master WHERE type = 'table' AND name LIKE 't%'")
        .all()
        .map((r) => r.name);

    beforeEach(async () => {
      dir = await mkdtemp(join(tmpdir(), "sbase-migrations-"));
    });
    afterEach(() => rm(dir, { recursive: true, force: true }));

    it("leaves nothing behind when a statement fails, so the fixed file can run again", async () => {
      const sqlite = new Database(":memory:");
      await migration("0001_a.sql", "CREATE TABLE t1 (id INTEGER);\nINSERT INTO missing VALUES (1);");
      await expect(runMigrations(sqlite, dir)).rejects.toThrow("missing");
      expect(names(sqlite)).toEqual([]);
      expect(recorded(sqlite)).toEqual([]);

      await migration("0001_a.sql", "CREATE TABLE t1 (id INTEGER);");
      expect((await runMigrations(sqlite, dir)).applied).toEqual(["0001_a.sql"]);
    });

    it("runs the statements that are still missing when part of a file already exists", async () => {
      const sqlite = new Database(":memory:");
      sqlite.exec("CREATE TABLE t1 (id INTEGER); INSERT INTO t1 VALUES (7);");
      await migration(
        "0001_a.sql",
        "CREATE TABLE t1 (id INTEGER);--> statement-breakpoint\nCREATE TABLE t2 (id INTEGER);",
      );
      expect((await runMigrations(sqlite, dir)).skipped).toEqual(["0001_a.sql"]);
      expect(names(sqlite)).toEqual(["t1", "t2"]);
      expect(sqlite.query("SELECT id FROM t1").all()).toEqual([{ id: 7 }]);
    });

    it("rebuilds a table without deleting the rows that refer to it", async () => {
      const sqlite = new Database(":memory:");
      sqlite.exec(`
        PRAGMA foreign_keys = ON;
        CREATE TABLE t1 (id INTEGER PRIMARY KEY);
        CREATE TABLE t2 (id INTEGER PRIMARY KEY, t1_id INTEGER REFERENCES t1(id) ON DELETE CASCADE);
        INSERT INTO t1 VALUES (1);
        INSERT INTO t2 VALUES (1, 1);
      `);
      await migration(
        "0001_a.sql",
        "CREATE TABLE t1_new (id INTEGER PRIMARY KEY);\nINSERT INTO t1_new SELECT id FROM t1;\nDROP TABLE t1;\nALTER TABLE t1_new RENAME TO t1;",
      );
      await runMigrations(sqlite, dir);
      expect(sqlite.query("SELECT t1_id FROM t2").all()).toEqual([{ t1_id: 1 }]);
      expect(sqlite.query("PRAGMA foreign_keys").get()).toEqual({ foreign_keys: 1 });
    });
  });

  it("splits every migration into statements that build the same schema", async () => {
    const schemaOf = (sqlite: Database) =>
      sqlite
        .query("SELECT type, name, sql FROM sqlite_master WHERE name NOT LIKE '%migrations%' ORDER BY type, name")
        .all();
    const whole = new Database(":memory:");
    const split = new Database(":memory:");
    for (const file of (await readdir(MIGRATIONS_DIR)).filter((f) => f.endsWith(".sql")).sort()) {
      const sql = await Bun.file(join(MIGRATIONS_DIR, file)).text();
      whole.exec(sql);
      for (const statement of splitStatements(sql)) split.exec(statement);
    }
    expect(schemaOf(split)).toEqual(schemaOf(whole));
  });
});
