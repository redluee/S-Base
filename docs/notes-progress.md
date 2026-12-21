# Notes — build progress

Status: IN PROGRESS
Run lock: 2026-12-21 01:05 Europe/Amsterdam (run 2)

## Done

Run 1 (20 Dec 23:45 – 21 Dec 00:30 Amsterdam):
- Foundation: migration `0060_notes.sql` (additive: `notes_items`, `notes_versions`, `notes_changes`, `notes_files`, `notes_import_sources`, FTS5 `notes_fts`), Drizzle schema, shared rules and per-type data types (`backend/src/shared/notes.ts`), `notes` permission in `DEFAULT_MODULES`, dashboard tile in `frontend/src/lib/modules.ts`, upload prefix `notes_`, API contract (`routes/notes.ts`), API client, lang files (`lib/notes-lang/*`), store contract (`app/notes/store-types.ts`).
- Sync (slice A): server revisions, append-only versions, conflict marks, resolve, purge with tombstones (`purged` in sync response), schema-version guard, per-type validation; offline engine with IndexedDB cache + queue, back-off, outdated state, local search, inheritance. **Milestone 0 gate test passes** (`backend/src/routes/notes-sync.test.ts`, two devices offline → conflict → versions → resolve).
- Search, files, exports (slice B): FTS5 search (diacritics-insensitive, prefix), upload dedupe by sha256 + read policy, full/safe Markdown zip export (`/api/notes/export/{full,safe}`), nightly CLI `bun run --cwd backend notes:export` (systemd timer example to go into the morning report: oneshot service running `bun run src/scripts/notes-export.ts` with `NOTES_BACKUP_DIR`, timer `OnCalendar=*-*-* 03:30:00`; media in `backend/uploads/notes_*` must be in backups).
- Imports (slice C): GSD and Obsidian planners + `run()` with dry run and report, import page `/notes/import`. Non-dry-run applies via `sync.applyServerChange`.
- UI (slice D): app shell (bottom nav phone / side nav desktop, sync indicator), Capture (+ `/notes/capture`), Timeline with filter chips + swipe + entry menu (pin, make task, archive, delete with undo), conflict picker, project page with pick-up card, Next (basic), Spaces (projects only). Real synced store wired in (`client.tsx` → `engine/use-notes-store`).
- `bun run test:all` green after integration (798 backend + 541 frontend tests).

## In progress

Review findings from run 1 (confirmed by review agent, not yet fixed) — fix these FIRST:
1. High — purge does not remove files: `notes-sync.ts` `purge` / `notes-sync-store.ts` `deleteItem` must also delete `notes_files` rows + files (`removeUpload`) that no other item of the user references.
2. Medium — a purged item is recreated by a stale device: in `notes-sync.ts` `apply`, a change with `baseRevision > 0` and no row must not insert; report it as purged (tombstone in `notes_changes`).
3. Medium — re-running an import overwrites the user's later edits silently (`notes-import-common.ts` `applyImportPlan` uses current revision + force). Use the revision recorded at import time (store it in `notes_import_sources` via a new additive column, or compare with the last import version) so user-changed items become conflicts or are skipped and reported.
4. Medium — one bad change blocks the queue: backend should return a per-change `rejected` result (add `"rejected"` to `NotesChangeStatus`) instead of throwing for one item; client (`engine/notes-engine.ts` `fail`) keeps rejected edits in a local "failed" list instead of dropping them.
5. Low — upload tests write into the real `backend/uploads` (gitignored, but should use a temp dir).

## Next

1. Fix the review findings above (with failing tests first).
2. Add non-dry-run import tests: GSD import creates items; re-run reports `updated` and no duplicates; same for an Obsidian zip; `notes_import_sources` rows exist; todo tables unchanged.
3. Obsidian attachments: upload via `NotesFiles` during import (currently only counted as `attachmentsPending` warnings); `![[img.png]]` embeds → attachments.
4. Browser check of Milestone 0 + imports at 375×812 and desktop on a scratch DB (`DB_PATH`), then `bun run build`.
5. Then v0.1 (plan step 3).

## Skipped

- Studying the owner's vault (`redluee/Mind-space`): this run had no `add_repo` tool and the clone was refused (no credentials for that repository). The Obsidian import is built from the spec's rules only. Unblock: a run with `add_repo` available, or the owner runs the dry run on his vault and reads the report.

## Decisions

- All item types live in one `notes_items` table with a typed JSON `data` column validated per type on the server (`notes-validate.ts`); this keeps sync, versions, conflicts, deletion marks and search uniform. New fields still ship with a schema version bump (`NOTES_SCHEMA_VERSION`) and, where a column is needed, an additive migration.
- Topics and habit check-ins are items too (`topic`, `checkin` types).
- The server change number is a global autoincrement (`notes_changes.seq`); clients pull `seq > since`.
- A conflicting edit is stored as its own version (conflict=true); the item keeps the server data and gets `conflict=true` until `resolve` picks a version. An accepted edit does not clear the mark.
- Purge sends ids in an optional `purged` list in the sync response.
- Offline photos are refused with a notice (uploads need a connection); text capture works offline.
- Contexts: college (minor, internship), work, zzp (photography, it), private; accents college blue, work orange, zzp purple, private teal.
- GSD import: a category mapped to "project" puts all its tasks in one project; tasks without category → private. Positions are zero-padded index strings.
- Obsidian import: context from frontmatter or top-folder name heuristic; daily notes → private journal entries at noon Amsterdam; unknown `type` → Page listed under "unfit".
- Export layout: `<context|geen-context>/<type>/<slug>.md` with frontmatter; full export lists media URLs in `media.txt`.
