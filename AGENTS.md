# S-Base

Bun workspace monorepo (`backend/`, `frontend/`). Features automated test suites across backend and frontend, plus pre-push validation.

## Commands (run from repo root)

| Command | What |
|---------|------|
| `bun run dev` | Concurrent backend (Elysia) + frontend (Next.js) |
| `bun run dev:backend` | Backend only on `:3001` |
| `bun run dev:frontend` | Frontend only on `:3000` |
| `bun run test` | Run backend and frontend test suites |
| `bun run test:all` | Backend typecheck (`tsc`, including tests) + Biome check (lint and format), all unit tests, frontend typecheck (`tsc`) + frontend ESLint |
| `bun run pre-push` | Pre-push checks (`test:all` + `build`) |
| `bun run db:migrate` | Run Drizzle SQLite migrations |
| `bun run db:seed` | Seed sample data (admin/admin, tester/tester) |
| `bun run db:user` | User management CLI (`backend/src/scripts/user-manager.ts` - create, pause, edit permissions) |
| `bun run --cwd backend db:push` | Push schema directly (drizzle-kit push). Changes `sbase.db` without a migration: do not use it, generate a migration instead |
| `bun run --cwd backend db:generate` | Generate migration files (drizzle-kit generate) |
| `bun run --cwd frontend lint` | ESLint (frontend only) |
| `bun run --cwd frontend build` | Next.js production build |

When committing and pushing to `main`, rely on the enforced Git pre-push hook to run `test:all` and `build` once. Do not run `bun run pre-push` immediately before `git push`; use it for standalone validation when no push follows. Never bypass the hook. Backend tests preload an in-memory database and temporary Minecraft fixture directories via `backend/bunfig.toml`.

In restricted agent sandboxes, Git writes to `.git`, SSH pushes, and Next.js Turbopack builds require expanded execution permission. Request that execution permission from the outset for commits, pushes (including their pre-push hook), and standalone builds. Turbopack's build workers bind a local port; an `Operation not permitted` error there is an execution restriction, not an application failure. Keep the production build and all validation checks enabled.

## Architecture

- **Backend** (`backend/src/index.ts`, routes in `backend/src/routes/`): Elysia.js on port `:3001`, Drizzle ORM + `bun:sqlite` (WAL mode). Session-based auth via `session_id` cookie (7-day expiry). Module-level permissions checked via `AuthService.moduleAccessCheck()`.
- **Frontend** (`frontend/src/`): Next.js 16.5.3 App Router (React 19, Tailwind CSS v4). Proxies `/api/*` → `localhost:3001/api/*` via `next.config.ts` rewrites.
- **API clients**:
  - `src/lib/api/` for client components (uses `/api/*` proxy rewrite, forwards credentials). Every request names the user the page was rendered for (`x-page-user`); the backend refuses it with 409 `auth.userChanged` when another tab logged in as someone else.
  - `src/lib/server-api.ts` for server components (direct fetch to `http://localhost:3001`, forwards incoming request cookies/headers).
- **Database**: SQLite at repo root `sbase.db` (gitignored). Schema split per module in `backend/src/db/schema/`.

## Modules & Domains

Backend routes and frontend views are structured around discrete domain modules:
- **Recipes** (`recipes`): Recipe book, ingredient calculations, cooking steps, photo storage, ratings (0–10), statuses (`"to try"`, `"success"`, `"needs tweak"`, `"failure"`, `"archived"`). Also owns the wine collection (inventory, regions, grape types, tasting notes, ratings) under the same `recipes` permission.
- **Workouts** (`workout`): Workout routines, exercise templates, active workout session tracker, logs, offline caching. Also owns body measurements and progress photos under the same `workout` permission, and the user's own sports (`sports` with a name and icon, `sport_activities` per day) with the activity page (`/workouts/activity`: year calendar, streaks, weekly rhythm per sport). The sport picker is shared with the dashboard in `frontend/src/components/sports/`; icon keys are `SPORT_ICONS` in `backend/src/shared/workout.ts`. A removed sport with history is hidden, never deleted.
- **Cashflow** (`cashflow`): Invoicing (PDF, mail, reminders, payment date), expenses with receipts, client records, projects, trade names, and an overview per year. The UI follows the finance visual language: see `frontend/src/app/cashflow/DESIGN.md` and `frontend/src/app/cashflow/AGENTS.md`.
- **Finance** (`finance`): Personal bank accounts (display name, shape and colour per account) with balance history, ING CSV and CAMT.053 XML statement import (account matching, opening balances), transactions with internal-transfer detection and an activity list (filter, sort, group), monthly budget, recurring subscriptions (merging, payment history), balance chart with scrubbing over month/year/all-time/custom periods (custom at least 7 days), per-account balance history, data wipe. Amounts always show exact cents. The UI follows its own `frontend/src/app/finance/DESIGN.md`; see `frontend/src/app/finance/AGENTS.md`.
- **Pulse** (`pulse`): System administration, active user management, module permission toggles, system metrics.
- **Minecraft** (`minecraft`): Server instance monitoring, player tracking, backups.
- **Minor** (`minor`): Minor study tracking (portfolio/sprints, user stories, dual acceptance/quality criteria checklists, evidence links, Show & Grow presentation mode, self-evaluations, teacher assessments, reflections, peer help / knowledge sharing, vacation sprint date auto-extensions, JSON/Excel/PDF export). See `backend/src/modules/minor/AGENTS.md` and `frontend/src/app/minor/AGENTS.md`. Minor data is also published to the public site `minor.stevenheijn.nl` through a snapshot API and n8n; see the "Publishing" section in `backend/src/modules/minor/AGENTS.md` and do not modify `~/Development/future-proof-met-ai` without explicit instruction.
- **Resume** (`resume`): Per-user CV builder (profile, ervaring/opleidingen library, multiple named resumes with fonts/column widths, live preview, PDF export). See `backend/src/modules/resume/AGENTS.md` and `frontend/src/app/resume/AGENTS.md`.
- **Movies** (`movies`, "Filmavond"): Per-user movie log (watches with rewatches, 1–5 rating, notes), watchlist, "not interested" picks, and content-based recommendations in plain TypeScript. Catalogue from the IMDb datasets in a separate, gitignored `movies-catalog.db` (`movies:import`), images and overviews from TMDB (`movies:media`, `TMDB_API_KEY`/`TMDB_READ_ACCESS_TOKEN`). UI follows the finance visual language. See `backend/src/modules/movies/AGENTS.md` and `frontend/src/app/movies/AGENTS.md`.
- **Lists** (`lists`, "Lijstjes"): Private per-user lists in three kinds, each with its own view: wishlist (groups as persons, prices, options to compare), checklist (scheduled groups, rounds with a saved snapshot) and collection (`plain`, `quotes`, `stages`, `links`). Client-generated UUIDs make every write an idempotent PUT, so the frontend works offline through a replayed queue. Link previews go through an SSRF guard (`modules/lists/link-*.ts`); never fetch a user URL outside it. Rules live in `backend/src/shared/lists.ts`. See `docs/lists-spec.md` and `frontend/src/app/lists/README.md`. Motion shared with Todo lives in `frontend/src/components/motion/` (see its README).
- **Photos** (`photos`, "Momenten"): Per-user photo and video library. Originals in `PHOTOS_DIR`, web twins in `PHOTOS_CACHE_DIR`, embeddings in `PHOTOS_INDEX_PATH` (the last two are rebuildable). Resumable chunked uploads with SHA-256 dedupe, automatic events on a timeline, flashback stories, faces, places, Dutch/English search, 30-day trash and per-event guest links (`/m/[token]`). `photos-worker/` (Python, its own systemd user service, not restarted by the deploy script) makes the twins and runs the models; `android/` is the backup app. Never write to originals and never send images or queries to an outside service. See `docs/photos-spec.md`.

- **Dashboard** (no permission of its own): the start page. `backend/src/modules/dashboard/` composes the module services into one `GET /api/dashboard` with a small glance per module the user may open; a failing module is left out, never fatal. `frontend/src/app/dashboard/` renders the greeting, attention signals, bento tiles (`tile-layout.ts`; order, sizes and visibility are saved per user through `/api/dashboard/layout`, shared rules in `backend/src/shared/dashboard.ts`), and the ⌘K menu (`shortcuts.ts`). The todo tile has a plus button (`tile-add-task.tsx`) that opens the todo quick-add sheet (`dashboard-quick-add.tsx`). The workout tile marks each day as workout, sport, both or rest (`week-dots.tsx`); its sport button logs the last used sport for today and its dots open a sheet for other sports, the last seven days and the user's own sport list (`components/sports/sport-sheet.tsx`). Sports live in `sport_activities`, apart from workout sessions, so they never count towards volume or records. A new module adds an entry in `DASHBOARD_MODULES`, a glance, a case in `tile-content.tsx`, a glyph in `components/module-icon.tsx` and an identity colour (see "Module identity" in `DESIGN.md`).

## Android app

`mobile/` is the native app for every module (Kotlin, Compose), with its own `mobile/AGENTS.md` and `mobile/README.md`. It uses the same API as the web app and works offline through stored documents and an outbox. An API change must keep working for the installed app. Every write may carry an `Idempotency-Key`; `backend/src/utils/idempotency.ts` answers a repeated one from `handled_requests` without carrying it out again. After changing a lang file run `bun run scripts/mobile-lang.ts`. `android/` is the separate photo backup app.

## Environments & Infrastructure

- **Development (`dev`)**: Local environment running via `bun run dev`. Authentication is tested via session cookies with seed users or dev headers.
- **Production (`prod`)**: Hosted on a private server running **Fedora Linux**. External traffic and authentication pass through `cloudflared` (Cloudflare Access / Tunnels, injecting headers like `cf-access-authenticated-user-email`). `frontend/src/lib/cf-access.ts` verifies the signed token when `CF_ACCESS_TEAM_DOMAIN` and `CF_ACCESS_AUD` are set. The backend listens on every interface because n8n calls it from a container (`docs/n8n/README.md`); do not default it to loopback.
- **Deploys**: a push to `main` runs `.github/workflows/deploy.yml`: a clean-install `verify` job (`test:all` + staging build) on a GitHub runner, then `scripts/deploy.sh` on the server's self-hosted runner. The script builds into `frontend/.next_build` (typechecked with `frontend/tsconfig.staging.json`), migrates and swaps the build only after it passes, health-checks the restarted service, and rolls code and build back on failure. Logs land in `deploy-logs/` on the server. Keep tracked files on the server unmodified; the script refuses to deploy over local changes.
- **Debugging & Development Note**: When developing features or fixing issues, always take into account that user-reported errors may have occurred in the production environment. Such issues may not be directly or identically reproducible in the local dev environment due to differences in OS (Fedora Linux), reverse proxy / tunnel behavior (`cloudflared`), proxy headers, cookie policies, or networking. Keep these differences in mind when analyzing stack traces or environment-sensitive features.

## Key conventions

- `backend/src/modules/` contains feature modules, instantiated at startup in `src/context.ts`. Elysia routes live in `src/routes/<module>.ts` and are mounted from `src/index.ts`. See "Development rules" below for structure.
- **Language**: Backend code stays in English without comments. Frontend UI is in Dutch — all user-facing strings use `t()` from `@/lib/lang`.
- **Design System**: Strict adherence to `DESIGN.md` ("The Signal Panel" aesthetic):
  - Pitch black background (`#000000`) with tonal card layering (Dark Slate `oklch(0.205 0 0)`), no default shadows.
  - The accent (`brand`, Signal Green `#00e3a4` until the user picks another) used sparingly for active states / primary CTAs (≤10% of screen).
  - Typography: Space Grotesk for display headers (1 per page rule), Epilogue sans for body and labels.
  - No nested cards, no gradient text fills, no colored border stripes.
  - Exception: the finance module follows its own design system in `frontend/src/app/finance/DESIGN.md` (tokens in `frontend/src/app/finance/finance.css`). Cashflow uses the same tokens, with its own rules for calm lists and forms in `frontend/src/app/cashflow/DESIGN.md`.
- **Themes and accents**: every page works in the dark and the light theme and with any accent colour a user picks per module (`/settings`, `/api/appearance`, `backend/src/shared/appearance.ts`). Use tokens (`brand`, `text-on-brand`, `positive`, zinc, `fin-*`), never a hex value for a colour of the interface; what lies on a photo stays dark with `data-theme="dark"`. See "Themes and accents" in `DESIGN.md`. A new module also gets a colour in `IDENTITY_COLORS`.
- **Responsive**: Every page must be fully functional and designed for both mobile (min 44×44px tap targets) and desktop. The base layer of `globals.css` gives plain controls their size on touch screens; utilities on the element win from it.
- **Testing**: Run `bun run test` or `bun run test:all` before pushing. Backend tests use in-memory SQLite (`DB_PATH=:memory: bun test`).
- Backend uses `bun:sqlite` with WAL pragma + foreign keys enabled.
- Path alias `@/*` → `frontend/src/*` and `@backend/*` → `backend/src/*` (configured in frontend tsconfig).
- **Shared rules**: pure, framework-free rules and vocabularies that both sides need (statuses, enums, defaults, limits, calculations) live in `backend/src/shared/<module>.ts` and are imported by the frontend via `@backend/shared/...`. Frontend API types come from `backend/src/types/*` (derived from schema/service types), never hand-copied. Never duplicate such a rule on the frontend.
- **Modules registry**: backend permission keys live in `backend/src/auth/modules.ts` (`DEFAULT_MODULES`); the frontend module list (titles, colours, routes, protected paths, nav) lives in `frontend/src/lib/modules.ts`. Module layouts use `components/module-shell.tsx`, which fetches the user and enforces the permission once.
- **Sessions & uploads**: cookie handling is in `backend/src/auth/session-cookie.ts`; uploads (prefix per owning module, dir, URLs, serving) in `backend/src/utils/uploads.ts` + `routes/uploads.ts`.
- **Tests**: route tests use `backend/src/test-http.ts` (`login`, `call`, `upload`); `setupTestDb()` runs the real migrations.

## Development rules

Apply these to new code and to code you touch. Do not rewrite untouched modules. Leave touched code more consistent than you found it, within the task's scope. Read the module's own `AGENTS.md` first, if it has one.

**Backend structure**
1. A module is `modules/<name>/` with a thin `index.ts` exporting one service class. Logic lives in `<name>-<topic>.ts` files composed by delegation, never inheritance chains.
2. One `routes/<name>.ts` per module. Routes parse input and call the service; they hold no business logic.
3. Name the service after the module (`recipes`, `wines`) and use the module's own permission key; no aliases to another module's.
4. Split any file over ~300 lines (hard limit 500).

**Reference module:** `recipes` (`backend/src/modules/recipes/`, `backend/src/routes/recipes.ts`, `backend/src/routes/recipes.test.ts`). Copy its shape: `index.ts` composes topic classes as readonly properties (`recipes.catalog`, `recipes.wines`), routes declare `t` schemas for params/query/body and return service results directly.

**Error contract:** typed errors live in `backend/src/utils/errors.ts` (`ValidationError` 400, `NotFoundError` 404, `ConflictError` 409; `orNotFound()` for lookups). The constructor takes an i18n key named `<module>.<camelCaseName>` (shared ones: `common.*`, `upload.*`) plus optional details, and the central `onError` in `src/index.ts` answers `{ ...details, error: key }`. Elysia schema failures answer `{ error: "common.invalidRequest" }`. Failures of an upstream service (downloads, mail) may throw `new AppError(502, key)`. The frontend translates keys in `ApiError` (`lib/api/core.ts`); keys live in a per-domain lang file (`lib/<domain>-lang.ts`, spread into `lib/lang.ts`). Show errors with `apiErrorMessage(err, fallbackKey)`. Server pages wrap single-item fetches in `notFoundOn404()` from `lib/server-api.ts`.

**Frontend reference:** `app/recipes/`. Components, hooks and helpers used by one module live next to its routes (`app/recipes/recipe-form.tsx`, `app/recipes/wines/wine-form.tsx`), with their tests. Shared code stays in `components/` and `lib/`. API clients stay in `lib/api/<module>.ts`, and translations in `lib/<domain>-lang.ts` (spread into `lib/lang.ts`). `bun run test:all` typechecks the frontend (`bun run --cwd frontend typecheck`, test files included), so after moving files run it to catch broken imports.

**Backend behaviour**
5. Validate every body, query and param with an Elysia `t` schema on the route. `as any` is forbidden.
6. Modules throw typed errors (`ValidationError`, `NotFoundError`, `ConflictError`) carrying an i18n key. Never throw plain `Error` or return `null` for not-found. Routes never build error `Response`s; the central `onError` maps errors to 400/404/409.
7. The backend holds no user-facing text, only keys.
8. Handle uploads with `saveUpload`; do not duplicate file-handling code.

**Frontend**
9. Module code lives in `app/<module>/`: `page.tsx` (server fetch), `client.tsx` (interactivity), plus its own components, hooks and helpers. Only genuinely shared code goes in `components/` and `lib/`.
10. Server code uses `server-api.ts`, client code uses `lib/api/`. No raw `fetch`.
    - Data from the page that the client also changes: `useServerState` (`lib/use-server-state.ts`), so a refresh replaces it. Forms: `key={dataKey(data)}`, so a refresh with the same data keeps what is being typed.
    - Actions: `useActionError()` for the message and `ActionErrorScope` as the outer element of the page, so the message also shows inside an open window, `useConfirm()` before anything that cannot be undone, `ModalOverlay` or `BottomSheet` for dialogs (both hold the focus and close on Escape), `FormOverlay` for a form in a dialog (asks before a stray Escape or click discards what was typed).
    - Everything `fixed` to the bottom or over the whole screen also gets `stick-bottom` (`components/viewport-guard.tsx`), and an overlay that holds the page still uses `useScrollLock` (`components/motion/scroll-lock.ts`), never `overflow: hidden` on the page: iOS then misplaces fixed elements.
    - Fields show their text at 16px on touch screens (`globals.css`), because iOS zooms in on smaller ones; a field with larger text gets the class `large-field`. A grid that only gets columns from a breakpoint starts with `grid-cols-1`, or a long title makes the page wider than the phone.
    - A page that cannot be made shows `app/error.tsx`, which tries again by itself once the backend answers (`lib/use-retry-when-back.ts`); an unknown address or `notFound()` shows `app/not-found.tsx`.
    - A link that looks like a button is a `ButtonLink` (`components/ui/button-link.tsx`), never a `Button` that renders a link.
    - Every field has a label and every icon button a name (`aria-label`); check it with the keyboard.
    - Offline data goes through `lib/offline-storage.ts` and `lib/offline-queue.ts`, never straight to `localStorage`. Send a queue inside `oneTabAtATime()` (`lib/one-tab.ts`), so two tabs do not send the same change.
11. One lang file per domain, all strings via `t()`.
12. Style with Tailwind and `DESIGN.md` tokens. No inline `style={{}}` except for dynamic values.

**Tests**
13. New backend logic needs tests. A bug fix starts with a failing test that reproduces it.
14. Frontend tests cover `lib/` and utility logic, not every component.
15. Tests never touch `sbase.db` or real services.

**Commits**
16. Conventional Commits: `type(module): imperative summary`, with the module name from the list above (`recipes`, `cashflow`, …). One logical change per commit. Put a schema change and its migration in the same commit.

**Done means**
17. `bun run test:all` and `bun run build` pass (the pre-push hook enforces this), and UI changes were checked in a browser on mobile and desktop widths.
18. Backend Biome (`backend/biome.json`) runs as `biome check`: every lint rule is an error and unformatted files fail (2 spaces, 120 columns, double quotes; run `bunx biome format --write src` in `backend/`). `backend/tsconfig.check.json` typechecks tests too. Never silence a rule with `biome-ignore` or `as any`.
- **Privacy**: Personal data must never be written into the codebase. Never commit real user data, names, emails, addresses, or other personal information in code, comments, seed data, migrations, or documentation. Use placeholder or anonymized values instead.
- **Database preservation**: The local development database `sbase.db` contains custom user data and must NEVER be deleted, overwritten, or reset by the AI agent. Avoid running `bun run db:reset` or `bun run db:seed`. If schema migrations are needed, use non-destructive migrations. Dropping tables or wiping data via AI commands is strictly prohibited. When fields or tables are added or edited write a migration file for a production database to migrate to the new version.

## Next.js version caveats

**Next.js 16.5.3 is newer than most documentation and training data** — APIs, conventions, and file structure may differ from documented defaults. Before writing frontend code, check:
- `node_modules/next/dist/docs/` for authoritative guides
- Heed deprecation notices in the build output

See `frontend/AGENTS.md` for the canonical warning (also referenced by `frontend/CLAUDE.md`).

## Default users (after seed)

| Username | Password |
|----------|----------|
| admin | admin |
| tester | tester |
