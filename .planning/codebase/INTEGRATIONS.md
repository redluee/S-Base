---
last_mapped_commit: 0e52c35e4d1eb19ae53995c85078b95a2299aba5
last_mapped_at: 2026-12-29
---
# External Integrations

**Analysis Date:** 2026-12-29

Every variable is described in `.env.example`. Without its settings an integration is off and the rest keeps working.

| Service | For | Code | Settings |
|---------|-----|------|----------|
| Cloudflare Access | Single sign-on: `proxy.ts` sends a visitor with the Access header to `/api/auth/cf-exchange`, which logs in at the backend with the shared secret | `frontend/src/proxy.ts`, `frontend/src/lib/cf-access.ts`, `frontend/src/app/api/auth/cf-exchange/route.ts`, `backend/src/routes/auth.ts` | `INTERNAL_AUTH_SECRET`, `CF_ACCESS_TEAM_DOMAIN`, `CF_ACCESS_AUD`, `CF_DEV_EMAIL` (development) |
| SMTP | Sending invoices | `backend/src/lib/mailer.ts` | `SMTP_*` |
| Google Gemini | Recipe import, wine label recognition | `backend/src/lib/gemini.ts` | `GOOGLE_API_KEY`, `GOOGLE_AI_MODEL` |
| TMDB | Posters, overviews, streaming services | `backend/src/modules/movies/movies-media*.ts`, `movies-providers*.ts` | `TMDB_API_KEY` or `TMDB_READ_ACCESS_TOKEN` |
| IMDb datasets | Movie catalogue, by hand with `movies:import` | `backend/src/scripts/movies-import.ts` | `MOVIES_CATALOG_PATH` |
| Google Fonts | Fonts for resumes, stored in the uploads directory | `backend/src/modules/resume/fonts.ts` | |
| Mojang, Fabric | Server versions and downloads | `backend/src/modules/minecraft/minecraft-downloads.ts` | |
| Discord | Minecraft bot | `backend/src/modules/minecraft/discord-bot.ts` | `DISCORD_BOT_TOKEN`, `DISCORD_BOT_DEFAULT_SERVER` |
| n8n, outgoing | Asks to publish the minor site after self-evaluations are saved | `backend/src/modules/minor/publish-notifier.ts` | `N8N_WEBHOOK_URL`, `N8N_WEBHOOK_SECRET` |
| n8n, incoming | Reads the public snapshot and its files with a bearer token, from a container at `172.17.0.1:3001` | `backend/src/routes/minor.ts`, `docs/n8n/` | `MINOR_SNAPSHOT_TOKEN`, `MINOR_PUBLISH_USERNAME` |
| Any website | Preview of a link in a list | `backend/src/modules/lists/link-*.ts` | |

## Storage

- `sbase.db` (`DB_PATH`): all data. Daily `VACUUM INTO` in `BACKUP_DIR`, plus a copy before every deploy.
- `movies-catalog.db`: catalogue, can always be imported again.
- `backend/uploads/` (`UPLOADS_DIR`): photos, receipts, contracts and evidence. The prefix of a filename says which module owns it. **Not part of the database backup.**
- Minecraft servers and templates: `MC_SERVERS_DIR`, `MC_TEMPLATES_DIR`.

## CI and deploys

`ci.yml` checks pull requests and other branches. `deploy.yml` checks `main` and then runs `scripts/deploy.sh` on the server. See "Environments & Infrastructure" in `AGENTS.md`.
