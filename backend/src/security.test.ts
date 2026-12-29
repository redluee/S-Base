import { beforeAll, describe, expect, test } from "bun:test";
import { Database } from "bun:sqlite";
import { mkdtempSync, readdirSync, rmSync, writeFileSync } from "fs";
import { tmpdir } from "os";
import { basename, join } from "path";
import { RateLimiter, resolveHost, verifyInternalSecret, getClientIp } from "./security";
import { createBackup } from "./db/backup";
import { app } from "./index";
import { setupTestDb } from "./test-utils";

const withEnv = (env: Record<string, string | undefined>, run: () => void) => {
  const previous = Object.fromEntries(Object.keys(env).map((k) => [k, process.env[k]]));
  Object.assign(process.env, env);
  for (const [k, v] of Object.entries(env)) if (v === undefined) delete process.env[k];
  try {
    run();
  } finally {
    for (const [k, v] of Object.entries(previous)) {
      if (v === undefined) delete process.env[k];
      else process.env[k] = v;
    }
  }
};

describe("resolveHost", () => {
  test("listens on every interface in production, where n8n calls it from a container", () => {
    withEnv({ NODE_ENV: "production", HOST: undefined }, () => expect(resolveHost()).toBe("0.0.0.0"));
  });

  test("follows HOST", () => {
    withEnv({ HOST: "127.0.0.1" }, () => expect(resolveHost()).toBe("127.0.0.1"));
  });
});

describe("RateLimiter", () => {
  test("blocks after max hits and recovers after window", () => {
    let now = 0;
    const rl = new RateLimiter(2, 1000, () => now);
    rl.hit("k");
    rl.hit("k");
    expect(rl.check("k").allowed).toBe(false);
    now = 1001;
    expect(rl.check("k").allowed).toBe(true);
  });

  test("reset clears a key", () => {
    const rl = new RateLimiter(1, 1000);
    rl.hit("k");
    rl.reset("k");
    expect(rl.check("k").allowed).toBe(true);
  });
});

describe("verifyInternalSecret", () => {
  test("requires matching secret when configured", () => {
    withEnv({ INTERNAL_AUTH_SECRET: "s3cret" }, () => {
      expect(verifyInternalSecret("s3cret")).toBe(true);
      expect(verifyInternalSecret("wrong!")).toBe(false);
      expect(verifyInternalSecret(null)).toBe(false);
    });
  });

  test("refuses every request in production when no secret is configured", () => {
    withEnv({ NODE_ENV: "production", INTERNAL_AUTH_SECRET: undefined }, () => {
      expect(verifyInternalSecret(null)).toBe(false);
      expect(verifyInternalSecret("anything")).toBe(false);
    });
  });

  test("allows requests outside production when no secret is configured", () => {
    withEnv({ NODE_ENV: "development", INTERNAL_AUTH_SECRET: undefined }, () => {
      expect(verifyInternalSecret(null)).toBe(true);
    });
  });
});

test("getClientIp prefers cf-connecting-ip", () => {
  const req = new Request("http://x", { headers: { "cf-connecting-ip": "1.2.3.4", "x-forwarded-for": "5.6.7.8" } });
  expect(getClientIp(req)).toBe("1.2.3.4");
});

test("createBackup writes a copy and prunes old ones", () => {
  const dir = mkdtempSync(join(tmpdir(), "sbase-bk-"));
  const sqlite = new Database(":memory:");
  sqlite.run("CREATE TABLE t (a INTEGER)");
  createBackup(sqlite, dir, 1);
  Bun.sleepSync(5);
  createBackup(sqlite, dir, 1);
  expect(readdirSync(dir).length).toBe(1);
  rmSync(dir, { recursive: true, force: true });
});

test("createBackup keeps the last backup of earlier days when one day has many", () => {
  const dir = mkdtempSync(join(tmpdir(), "sbase-bk-"));
  const sqlite = new Database(":memory:");
  const add = (stamp: string) => writeFileSync(join(dir, `sbase-${stamp}.db`), "");
  for (const day of ["2026-01-01", "2026-01-02", "2026-01-03", "2026-01-04"]) {
    add(`${day}T08-00-00-000Z`);
    add(`${day}T20-00-00-000Z`);
  }
  for (const hour of ["10", "11", "12", "13"]) add(`2026-01-05T${hour}-00-00-000Z`);
  writeFileSync(join(dir, "notes.txt"), "");
  const newest = basename(createBackup(sqlite, dir, 3));
  expect(readdirSync(dir).sort()).toEqual([
    "notes.txt",
    "sbase-2026-01-04T20-00-00-000Z.db",
    "sbase-2026-01-05T12-00-00-000Z.db",
    "sbase-2026-01-05T13-00-00-000Z.db",
    newest,
  ]);
  rmSync(dir, { recursive: true, force: true });
});

describe("http hardening", () => {
  beforeAll(async () => {
    await setupTestDb();
  });

  test("health endpoint and security headers", async () => {
    const res = await app.handle(new Request("http://localhost/api/health"));
    expect(res.status).toBe(200);
    expect(res.headers.get("x-content-type-options")).toBe("nosniff");
  });

  test("login is rate limited after repeated failures", async () => {
    let last = 0;
    for (let i = 0; i < 12; i++) {
      const res = await app.handle(
        new Request("http://localhost/api/auth/login", {
          method: "POST",
          headers: { "Content-Type": "application/json", "cf-connecting-ip": "9.9.9.9" },
          body: JSON.stringify({ username: "nobody", password: "bad" }),
        }),
      );
      last = res.status;
    }
    expect(last).toBe(429);
  });
});
