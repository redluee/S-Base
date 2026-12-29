---
last_mapped_commit: 0e52c35e4d1eb19ae53995c85078b95a2299aba5
last_mapped_at: 2026-12-29
---
# Testing Patterns

**Analysis Date:** 2026-12-29

`bun test`, with tests next to the code. Commands are in `AGENTS.md`. One file: `DB_PATH=:memory: bun test src/routes/recipes.test.ts` in `backend/`, `bun test src/lib/offline-queue.test.ts` in `frontend/`.

## Backend

- `backend/src/test-setup.ts` is preloaded: an in-memory database and temporary directories for uploads, Minecraft and the catalogue. No TMDB keys.
- Every file runs in its own process (`--parallel`), so files cannot influence each other. Tests within a file share one database.
- `setupTestDb()` (`test-utils.ts`) runs the real migrations and creates the users `admin` and `tester`, both with every module.
- Routes: `login()`, `call(cookie, method, path, body)` and `upload()` from `test-http.ts`, against the real app.
- Expected errors: `expectError(() => service.x(), NotFoundError, "recipes.notFound")` for services; status and `{ error: key }` for routes.
- Outside services are passed in or replaced: `fetch` as an option, `inertPower` for power off, a fake mailer.
- `db/schema-parity.test.ts` compares the schema with the migrated database, `db/migrate.test.ts` runs old databases through the migrations.

## Frontend

- Pure logic: calculations, parsers, formatters, gestures, storage and the sync engines. No component tests; a component with logic worth testing keeps it in a separate file.
- Engines get a fake server and `memoryStorage()`; the tests let answers get lost, tabs close and sessions expire.
- `lib/lang.test.ts` fails on a translation key that is used but does not exist. A new `<domain>-lang.ts` needs no registration beyond `lib/lang.ts`.

## By hand

There is no browser test in the repository. Check screens at 390 and 1280 pixels, with the keyboard, and for the minor module also in the light theme.

## Rules

- A bug fix starts with a test that fails.
- Never use `sbase.db`, real data or real services.
- Dates: pass the current time in where the function takes it; the app counts days in Europe/Amsterdam (`backend/src/shared/dates.ts`).
