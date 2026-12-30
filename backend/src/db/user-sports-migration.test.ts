import { Database } from "bun:sqlite";
import { describe, expect, it } from "bun:test";
import { readdir } from "fs/promises";
import { join } from "path";
import { MIGRATIONS_DIR, splitStatements } from "./migrate";

const MIGRATION = "0073_user_sports.sql";

describe("user sports migration", () => {
  it("turns logged sports into each user's own list without losing a day", async () => {
    const sqlite = new Database(":memory:");
    const files = (await readdir(MIGRATIONS_DIR)).filter((file) => file.endsWith(".sql")).sort();
    const run = async (file: string) => {
      for (const statement of splitStatements(await Bun.file(join(MIGRATIONS_DIR, file)).text())) sqlite.run(statement);
    };
    sqlite.run("CREATE TABLE IF NOT EXISTS users (user_id INTEGER PRIMARY KEY)");
    sqlite.run("INSERT INTO users (user_id) VALUES (1), (2)");
    await run(files.find((file) => file.startsWith("0065_create_sport"))!);
    sqlite.run(`INSERT INTO sport_activities (user_id, date, sport) VALUES
      (1, '2026-01-05', 'running'), (1, '2026-01-06', 'padel'), (1, '2026-01-07', 'running'), (2, '2026-01-05', 'padel')`);

    await run(MIGRATION);

    const rows = sqlite
      .query(
        `SELECT a.user_id AS user, a.date, s.name, s.icon FROM sport_activities a
         JOIN sports s ON s.sport_id = a.sport_id AND s.user_id = a.user_id ORDER BY a.activity_id`,
      )
      .all();
    expect(rows).toEqual([
      { user: 1, date: "2026-01-05", name: "Hardlopen", icon: "run" },
      { user: 1, date: "2026-01-06", name: "Padel", icon: "padel" },
      { user: 1, date: "2026-01-07", name: "Hardlopen", icon: "run" },
      { user: 2, date: "2026-01-05", name: "Padel", icon: "padel" },
    ]);
    expect(sqlite.query("SELECT COUNT(*) AS count FROM sports").get()).toEqual({ count: 3 });
  });
});
