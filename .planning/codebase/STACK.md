---
last_mapped_commit: 0e52c35e4d1eb19ae53995c85078b95a2299aba5
last_mapped_at: 2026-12-29
---
# Technology Stack

**Analysis Date:** 2026-12-29

Exact versions are in `bun.lock`; ranges in the `package.json` files. This file only names what each part is for.

## Runtime and workspace

- **Bun**: runtime of the backend, package manager, test runner. Bun workspaces `backend/` and `frontend/`, one `bun.lock` in the root. The backend tests use `bun test --parallel`.
- **TypeScript 5** everywhere. SQL for migrations (`backend/migrations/*.sql`).

## Backend

| Package | For |
|---------|-----|
| `elysia`, `@elysiajs/cors` | HTTP server, `t` schemas, CORS |
| `drizzle-orm`, `drizzle-kit` | Queries on `bun:sqlite`, schema, generating migrations |
| `nodemailer` | Sending invoices over SMTP (`backend/src/lib/mailer.ts`) |
| `discord.js` | Minecraft bot (`backend/src/modules/minecraft/discord-bot.ts`) |
| `saxes` | Streaming XML parser for CAMT.053 bank statements |
| `@biomejs/biome` | Lint and format |

Gemini, TMDB, Google Fonts and n8n are called with plain `fetch`.

## Frontend

| Package | For |
|---------|-----|
| `next` 16.5.3, `react`, `react-dom` | App Router, server and client components |
| `tailwindcss` 4, `tw-animate-css` | Styling, tokens in `frontend/src/app/globals.css` |
| `@base-ui/react`, `class-variance-authority`, `clsx`, `tailwind-merge` | Primitives in `components/ui/` |
| `lucide-react` | Icons |
| `@react-pdf/renderer` | Invoice, portfolio and resume PDFs, loaded on demand |
| `pdfjs-dist` | Showing receipts and contracts inside the app |
| `exceljs` | Writing the portfolio workbook, loaded on demand |
| `jose` | Verifying the token of Cloudflare Access |
| `canvas-confetti` | Finishing a workout |
| `eslint`, `eslint-config-next` | Lint, including the React hook rules |

## Configuration

- Every environment variable is listed in `.env.example`, with its default.
- `backend/tsconfig.json` (editor) and `backend/tsconfig.check.json` (includes tests), `backend/biome.json`, `backend/bunfig.toml` (test preload), `backend/drizzle.config.ts`
- `frontend/tsconfig.json`, `frontend/tsconfig.staging.json` (build in `.next_build` during a deploy), `frontend/eslint.config.mjs`, `frontend/next.config.ts` (rewrite of `/api/*`, security headers, body limit)
- `.githooks/pre-push` runs `scripts/pre-push.sh`: `test:all` and `build` for a push to `main`, nothing for other branches.

## Production

Fedora server, systemd user service, `cloudflared` in front of the frontend on port 3000. See "Production" in `README.md`.
