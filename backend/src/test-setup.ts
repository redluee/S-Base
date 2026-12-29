import { afterAll } from "bun:test";
import { mkdirSync, mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const fixtureDir = mkdtempSync(join(tmpdir(), "sbase-backend-test-"));

process.env.NODE_ENV = "test";
process.env.DB_PATH = ":memory:";
process.env.MC_SERVERS_DIR = join(fixtureDir, "servers");
process.env.MC_TEMPLATES_DIR = join(fixtureDir, "templates");
process.env.UPLOADS_DIR = join(fixtureDir, "uploads");
process.env.MOVIES_CATALOG_PATH = join(fixtureDir, "movies-catalog.db");
process.env.PHOTOS_DIR = join(fixtureDir, "photos");
process.env.PHOTOS_CACHE_DIR = join(fixtureDir, "photos-cache");
process.env.PHOTOS_INDEX_PATH = ":memory:";
process.env.PHOTOS_WORKER_TOKEN = "test-worker-token";
mkdirSync(process.env.PHOTOS_DIR, { recursive: true });
delete process.env.TMDB_API_KEY;
delete process.env.TMDB_READ_ACCESS_TOKEN;

afterAll(() => rmSync(fixtureDir, { recursive: true, force: true }));
