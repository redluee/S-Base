---
last_mapped_commit: 0e52c35e4d1eb19ae53995c85078b95a2299aba5
last_mapped_at: 2026-12-29
---
# Codebase Structure

**Analysis Date:** 2026-12-29

```
S-Base/
├── backend/
│   ├── migrations/            # Drizzle SQL migrations and their snapshots
│   └── src/
│       ├── index.ts           # App: CORS, headers, health check, onError, mounting routes, startup
│       ├── context.ts         # The service instances and the auth plugins
│       ├── security.ts        # Headers, CORS origin, rate limiter, internal secret
│       ├── auth/              # Login, sessions, permission keys (modules.ts), cookie
│       ├── routes/            # One file per module, with route tests
│       ├── modules/<name>/    # Service per module: thin index.ts plus <name>-<topic>.ts
│       ├── shared/            # Pure rules and vocabularies, also imported by the frontend
│       ├── types/             # API types derived from schema and services, used by the frontend
│       ├── db/                # Client, migrations runner, backup, paths, schema/ per module
│       ├── lib/               # Mailer, Gemini
│       ├── utils/             # Errors, uploads, schema helpers, search, validation
│       ├── scripts/           # Seed, user manager CLI, movie import
│       └── test-*.ts          # Test preload, test database, HTTP helpers
├── frontend/
│   └── src/
│       ├── app/<module>/      # page.tsx (server fetch), client.tsx, own components, hooks, tests
│       ├── components/        # Used by several modules: shell, header, ui/, motion/
│       ├── lib/               # Used by several modules: api/, server-api.ts, *-lang.ts, offline store
│       └── proxy.ts           # Login redirect, runs before every page
├── scripts/                   # deploy.sh, pre-push.sh
├── docs/                      # Specifications and the n8n workflow
└── sbase.db                   # Local database, gitignored; never delete or reset
```

## Where things go

| You add | Put it in |
|---------|-----------|
| An endpoint | `backend/src/routes/<module>.ts`, with a `t` schema; one line that calls the service |
| Logic | `backend/src/modules/<module>/<module>-<topic>.ts`, exposed by the service in `index.ts` |
| A rule both sides need | `backend/src/shared/<module>.ts` |
| A table or column | `backend/src/db/schema/<module>.ts`, then `bun run --cwd backend db:generate` |
| A client call | `frontend/src/lib/api/<module>.ts` (browser) or `frontend/src/lib/server-api.ts` (server page) |
| A screen part | `frontend/src/app/<module>/` next to its page |
| A text | `frontend/src/lib/<domain>-lang.ts` |
| A module | Everything above, plus `backend/src/auth/modules.ts`, `backend/src/context.ts`, `backend/src/index.ts`, `frontend/src/lib/modules.ts` and the dashboard steps in `AGENTS.md` |

## Naming

- Files and folders in kebab-case, tests next to the code as `<name>.test.ts`.
- Routes of the app use Dutch or English paths as they grew; do not rename them, bookmarks and the ⌘K menu use them.
- `games/minecraft` is the Minecraft module, `workouts` the `workout` module, `recipes/wines` the wines.

## Not in git

`sbase.db`, `movies-catalog.db`, `backend/uploads/`, `backups/`, `deploy-logs/`, `frontend/.next*`.
