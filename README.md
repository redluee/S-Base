# S-Base

Multi-app platform for personal use and development: recipes, workouts, measurements, wines, cashflow, minecraft server control, minor study tracking and system administration (Pulse).

## Stack

| Layer | Technology |
|-------|-----------|
| Runtime | [Bun](https://bun.sh) |
| Frontend | [Next.js](https://nextjs.org) (App Router) + React, Tailwind CSS |
| Backend | [Elysia.js](https://elysiajs.com) |
| ORM | [Drizzle ORM](https://orm.drizzle.team) |
| Database | SQLite (`bun:sqlite`, WAL mode) |

The repo is a Bun workspace monorepo (`backend/`, `frontend/`). The frontend proxies `/api/*` to the backend on port `3001`.

## Development

### Prerequisites

- [Bun](https://bun.sh) (latest)

### Getting started

```bash
bun install
cp .env.example .env      # optional, all development defaults work without it
bun run db:migrate        # create/upgrade the SQLite database (sbase.db in the repo root)
bun run db:seed           # sample data + default users (development only)
bun run dev               # backend + frontend
```

| Service | URL |
|---------|-----|
| Frontend | http://localhost:3000 |
| Backend | http://localhost:3001 |

Run one side only with `bun run dev:backend` or `bun run dev:frontend`.

Seeded users (development only): `admin` / `admin` and `tester` / `tester`.

> `db:seed` writes sample data into `sbase.db`. Skip it if you already have a database you want to keep.

### Useful commands

| Command | What |
|---------|------|
| `bun run test` | Backend and frontend tests (backend uses in-memory SQLite) |
| `bun run test:all` | Tests, typechecks (backend and frontend), Biome and ESLint |
| `bun run pre-push` | `test:all` + production build |
| `bun run db:user` | User management CLI (create, pause, edit permissions) |
| `bun run --cwd backend db:generate` | Generate a Drizzle migration after a schema change |

### Android

The native app is in `mobile/` (see `mobile/README.md`); the photo backup app is in `android/`.

## Production

Production runs on a Linux server (Fedora) behind `cloudflared` (Cloudflare Access / Tunnel). Only the Next.js frontend is exposed through the tunnel. The backend listens on every interface, because n8n reads the minor snapshot from its container through the Docker host address (`172.17.0.1:3001`, see `docs/n8n/README.md`). Block port `3001` for other machines in the firewall. `HOST=127.0.0.1` closes it off completely, but also stops n8n from publishing the minor site.

### 1. Install and build

```bash
git pull
bun install --frozen-lockfile
bun run build
```

### 2. Configure the environment

Create a `.env` (see `.env.example` for every option) or set the variables in your service manager. Required:

| Variable | Purpose |
|----------|---------|
| `INTERNAL_AUTH_SECRET` | Shared secret for backend **and** Next.js server (used by `/api/auth/cf-login`). Generate with `openssl rand -hex 32`. Without it the backend refuses every Cloudflare login. |
| `ALLOWED_ORIGINS` | Comma-separated origins allowed for cross-origin API requests, e.g. `https://base.example.com`. Empty means same-origin only. |

Strongly recommended, both for the Next.js server:

| Variable | Purpose |
|----------|---------|
| `CF_ACCESS_TEAM_DOMAIN` | Team domain of Cloudflare Access, e.g. `example.cloudflareaccess.com` |
| `CF_ACCESS_AUD` | Audience tag of the Access application |

With these, a Cloudflare login needs the token that Cloudflare signed. Without them the plain `cf-access-authenticated-user-email` header is believed, so anyone who can reach port `3000` without going through the tunnel (home network, VPN) can log in as any user whose address they know.

Optional: `DB_PATH`, `UPLOADS_DIR`, `PORT` (default `3001`), `HOST` (default `0.0.0.0`), `BACKUP_DIR`, `BACKUP_KEEP` (default `14`) and the settings of single modules (Minecraft, Discord, SMTP, Gemini, TMDB, minor publishing).

`API_URL` (default `http://127.0.0.1:3001/api`) is read while the frontend is **built**: Next stores the address of the `/api/*` rewrite in the build output, so changing it needs a new build.

### 3. Prepare the database

```bash
bun run db:migrate
```

Migrations are non-destructive; run them on every deploy. **Do not run `db:seed` in production** (it refuses unless `ALLOW_PROD_SEED=1`).

The backend logs a warning at startup in production while `admin/admin` or `tester/tester` still work. Create a real user and remove or change the defaults:

```bash
bun run db:user create <username> <password> [email] [modules]
bun run db:user change-password <username> <new-password>
bun run db:user --help
```

### 4. Start

```bash
bun run start
```

This runs the backend (`NODE_ENV=production`, port `3001`) and the frontend (`next start`, port `3000`). Point the `cloudflared` tunnel at `http://localhost:3000`.

To run each side as its own service (for example with systemd), use:

```bash
bun run start:backend
bun run start:frontend
```

Both need the same `INTERNAL_AUTH_SECRET`, and both must be started from the repo root.

### 5. Verify

```bash
curl http://127.0.0.1:3001/api/health
# {"status":"ok","uptime":...}
```

### Operations

- **Backups**: in production the backend writes a daily SQLite snapshot (`VACUUM INTO`) to `BACKUP_DIR` (default `<db dir>/backups`) (also shortly after every start). It keeps the newest `BACKUP_KEEP` files (default 14) and the last one of each of the newest `BACKUP_KEEP` days, so a day with many deploys does not push out the older days. Uploaded files (`UPLOADS_DIR`, default `backend/uploads/`: photos, receipts, contracts, evidence) are not in these snapshots. Copy both off the machine regularly.
- **Logs**: errors are logged as JSON to stdout/stderr, so `journalctl` works when run under systemd. Clients only see generic 500 responses.
- **Login rate limiting**: login attempts are limited per IP and per username.
- **Updating**: `git pull && bun install --frozen-lockfile && bun run build && bun run db:migrate`, then restart the services.
- **CI**: `.github/workflows/ci.yml` runs `test:all` and `build` on pull requests and non-main pushes.
