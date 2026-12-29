---
last_mapped_commit: 0e52c35e4d1eb19ae53995c85078b95a2299aba5
last_mapped_at: 2026-12-29
---
# Codebase Concerns

**Analysis Date:** 2026-12-29

Only limitations that exist in the current code. Remove an entry when it is solved.

## Data

**Two devices editing the same workout:**
- The whole session is sent on every save, so the last device to save wins for sets both of them changed.
- Files: `frontend/src/app/workouts/session/`, `backend/src/modules/workout/`
- Within one device, tabs and lost connections are handled by the offline store.

**Late workout sync after the 12-hour cleanup:**
- Starting a new workout removes open sessions of more than 12 hours old in which the server knows no completed set. A device that was offline all that time can then no longer save its sets.
- The app sends pending work first when it opens, so this needs a second device.
- Files: `backend/src/modules/workout/workout-sessions.ts` (`cleanupEmpty`)

**Files of deleted records:**
- Photos of deleted wines stay in the uploads directory. Nothing removes user files that no record points to any more.
- Files: `backend/src/utils/uploads.ts`

**Recipes and wines are shared:**
- Everyone with the `recipes` permission sees and edits the same recipes and wines. All other modules are per user.

## Security

**The Cloudflare login must be configured to be safe:**
- With `CF_ACCESS_TEAM_DOMAIN` and `CF_ACCESS_AUD` set, only a token signed by Cloudflare logs someone in. Without them the email header is believed, and anyone who reaches port 3000 without the tunnel can log in as any user.
- Files: `frontend/src/lib/cf-access.ts`

**Login errors are distinct:**
- The login answers an unknown user, a wrong password and a paused account differently, so it can be used to find out which usernames exist. Attempts are limited per IP and per username.
- Files: `backend/src/routes/auth.ts`, `backend/src/auth/index.ts`

**`db:push` works on the real database:**
- `bun run --cwd backend db:push` changes the database that `DB_PATH` points to, which is `sbase.db` by default, without a migration and possibly with data loss. Use `db:generate` and `db:migrate`.

**Advisories without a compatible update:**
- `bun audit` reports `unzipper` through `exceljs` (high) and a few moderate ones that are held back by the packages that use them. `exceljs` only writes files here and never opens an uploaded one.

**The backend port is open on every interface:**
- n8n reads the minor snapshot from its container at `172.17.0.1:3001`, so the backend cannot listen on `127.0.0.1` only. Other machines are kept out by the firewall of the server, not by the code. Someone who can reach the port directly can also choose the client address that the login limit counts (`cf-connecting-ip`, `x-forwarded-for`).
- Files: `backend/src/security.ts`, `docs/n8n/README.md`

## Operations

**Production differs from development:**
- Cloudflare Access headers, `cloudflared`, cookies with the secure flag and Fedora only exist in production. Use `CF_DEV_EMAIL` to simulate the header.
- Files: `backend/src/security.ts`, `frontend/src/proxy.ts`, `frontend/src/app/api/auth/`

**The backend address is part of the frontend build:**
- `API_URL` is read when the frontend is built, because Next stores the rewrite in the build output. Changing it needs a new build.

**Upload size:**
- `frontend/next.config.ts` lets bodies of up to 128 MB through, the limit of the backend. Cloudflare may refuse them earlier (100 MB on some plans).

**Minecraft servers and deploys:**
- Servers run in tmux, started by the backend. Whether they survive a restart of the backend service depends on `KillMode` in the systemd unit, which is not part of this repository.

**SQLite has one writer:**
- WAL mode allows readers next to one writer, with a busy timeout of 5 seconds. Fine for a handful of users; keep transactions short.

## Performance

**PDF and Excel in the browser:**
- Portfolio, invoice and resume PDFs (`@react-pdf/renderer`) and the portfolio workbook (`exceljs`) are built on the main thread, which is noticeable on a slow phone. Both libraries are loaded on demand.

## Tests

**No browser tests in the repository:**
- Logic, routes, storage and sync engines have tests. Screens, focus, gestures and layout are checked by hand at 390 and 1280 pixels.

**Not covered:**
- Discord bot against the real Discord API, sending over SMTP, TMDB and Gemini against the real services, and power off and system updates in Pulse.
