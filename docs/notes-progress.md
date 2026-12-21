# Notes — build progress

Status: FINISHED
Run lock: none

## Done

Run 1 (20 Dec 23:45 – 21 Dec 00:30 Amsterdam):
- Foundation: migration `0060_notes.sql` (additive: `notes_items`, `notes_versions`, `notes_changes`, `notes_files`, `notes_import_sources`, FTS5 `notes_fts`), Drizzle schema, shared rules and per-type data types (`backend/src/shared/notes.ts`), `notes` permission in `DEFAULT_MODULES`, dashboard tile in `frontend/src/lib/modules.ts`, upload prefix `notes_`, API contract (`routes/notes.ts`), API client, lang files (`lib/notes-lang/*`), store contract (`app/notes/store-types.ts`).
- Sync (slice A): server revisions, append-only versions, conflict marks, resolve, purge with tombstones (`purged` in sync response), schema-version guard, per-type validation; offline engine with IndexedDB cache + queue, back-off, outdated state, local search, inheritance. **Milestone 0 gate test passes** (`backend/src/routes/notes-sync.test.ts`, two devices offline → conflict → versions → resolve).
- Search, files, exports (slice B): FTS5 search (diacritics-insensitive, prefix), upload dedupe by sha256 + read policy, full/safe Markdown zip export (`/api/notes/export/{full,safe}`), nightly CLI `bun run --cwd backend notes:export` (systemd timer example to go into the morning report: oneshot service running `bun run src/scripts/notes-export.ts` with `NOTES_BACKUP_DIR`, timer `OnCalendar=*-*-* 03:30:00`; media in `backend/uploads/notes_*` must be in backups).
- Imports (slice C): GSD and Obsidian planners + `run()` with dry run and report, import page `/notes/import`. Non-dry-run applies via `sync.applyServerChange`.
- UI (slice D): app shell (bottom nav phone / side nav desktop, sync indicator), Capture (+ `/notes/capture`), Timeline with filter chips + swipe + entry menu (pin, make task, archive, delete with undo), conflict picker, project page with pick-up card, Next (basic), Spaces (projects only). Real synced store wired in (`client.tsx` → `engine/use-notes-store`).
- `bun run test:all` green after integration (798 backend + 541 frontend tests).

Run 2 (21 Dec 01:05 – 01:45 Amsterdam):
- All 5 run-1 review findings fixed with tests: purge removes orphaned files (also URLs inside item text and version history; only the user's own `notes_files` rows), stale device can't recreate a purged item (`purged` result + tombstone), per-change `rejected` results (client keeps them in a persisted `failed` list, count shown next to the sync indicator; rebase only on accepted/conflict), re-import keeps user edits (migration `0061_notes_import_revision.sql`, report `changedByUser` / `removedByUser`), test uploads go to a temp dir (`UPLOADS_DIR` env in `backend/src/db/paths.ts`).
- Non-dry-run import tests for GSD and a synthetic Obsidian zip (idempotent, todo tables untouched).
- Obsidian attachments stored through `NotesFiles` during import (dedupe by sha256; only for notes that are applied); unreferenced files reported.
- v0.1 part: Question and To try from the entry menu, Copy for AI (entry, project, pick-up card, to-try list), project questions with quiet fold, Day screen (habits strip, journal, today's entries, 2 to-try picks), to-try list on Spaces, meeting page `/notes/meeting/[id]` + weekly stand-up panel, Android share target (GET → `/notes/capture` prefill), desktop shortcuts (`n`, `1`–`5`, `?` toggles hints).
- Review of the whole run diff done; confirmed findings fixed (stand-up free text is now kept).
- Browser check (scratch DB, dev server) at 375×812 and 1440×900: all five screens render, no console errors, no horizontal overflow, capture → timeline → server search works. Only sub-44px targets are the shared S-Base header (skip link, logo, user button), not notes. `bun run test:all` (818 + 574) and `bun run --cwd frontend build` pass.

Run 3 (21 Dec 02:06 – 02:40 Amsterdam):
- Run-2 findings fixed: stand-up proposals persist via `handledProposals` on the meeting (accept/edit/drop write summary + keys in one patch); meeting screen has people (chip toggle, inline create) and follow-up questions; shared links auto-save as an entry once (ref guard + query strip, toast with undo); summary textarea shown for stand-ups.
- Spaces: context chips; projects and lists first, then people, pages, topics; add-by-name for each. Person page `/notes/person/[id]` (all fields, needs/plan when ZZP, entries and meetings). List page `/notes/list/[id]` (quick add, for whom on wishlists, link, check, done folded).
- Page `/notes/page/[id]` with Markdown body, project, topics, version list with view + restore; topic page `/notes/topic/[id]`; deliverables portfolio on the project page (grouped by status, edit, feedback, linked-item count).
- Failed changes sheet (retry / discard) next to the sync indicator; long-press (450 ms) on timeline rows opens the action menu; question rewording with earlier formulations from versions.
- Review of the run diff: fixed page editor overwriting synced edits (now adopts remote text when untouched; restore no longer undone by unmount save), retry keeps the original base revision (newer server edit → conflict, not overwrite), topic page hides archived items.
- Topics on entries: "Onderwerpen" in the entry menu opens a picker (toggle, create, open topic page); topic names show as labels on timeline rows. Project page has a "Kennis" section (pinned entries + the project's pages, new page button); pages get a deliverable picker.
- Browser check (scratch DB) at 375×812 and 1440×900 for spaces, person, list, page, topic, project: no console errors, no overflow, no sub-44px targets in `main`. `bun run test:all` green.

Run 4 (21 Dec 03:06 – 03:40 Amsterdam):
- Rest of v0.1: entries (home project), questions and meetings link to a deliverable (`deliverable-sheet.tsx`); archived/deleted topics hidden in row labels (`visibleTopics`); share query survives the login redirect (`lib/login-redirect.ts`: `safeNext` same-origin only, `proxy.ts` → `/?next=…`, `x-return-to` header for expired sessions, login form honours `next`; also closed an open redirect `//evil` in `api/auth/cf-exchange`); person page entries use `TimelineRowView`; keyboard toolbar above the on-screen keyboard on capture (Taak / Vraag / Proberen, coarse pointers only).
- v0.2 attachments: capture takes any files (photo/video/recording/file by mime) and records audio (MediaRecorder); `entry-attachments.tsx` renders video/audio players and file chips on timeline rows; uploads serve notes audio/video inline with HTTP Range (206/416, invalid ranges ignored) — other modules keep download-only.
- v0.2 archive/trash/purge: `/notes/archive` and `/notes/trash` (restore, purge with confirm, empty trash), links at the bottom of Spaces; store `purge(item)` (online only); server auto-purge of items in the trash > 30 days, at most hourly per user, run after a sync's changes are applied (so a late restore wins); the trash period is counted from the server's clock (server stamps `deletedAt` when an item enters the trash). `notes-engine.ts` split (`engine/notes-items.ts`).
- v0.2 habit statistics: chart button per habit on Day opens a calm stats panel (30-day grid, current/longest streak, completion rate, number habits average/total); Day keys now use Amsterdam days.
- Review of the run diff: fixed auto-purge ordering (data loss), server-time trash stamp, invalid byte ranges, concurrent-purge 404. Redirect/inline-serving security checked clean.
- Browser check (scratch DB) at 375×812 and 1440×900: timeline, Day + habit stats, capture with file chip, archive, trash, Spaces links, logout → `/?next=` → back to capture: no console errors, no overflow, no sub-44px targets. Fixed nested `<main>` in notes screens. `bun run test:all` (825 + 642) and `bun run --cwd frontend build` pass.

Run 5 (21 Dec 04:05 – 04:35 Amsterdam):
- Polish, speed: timeline renders a window (last 14 days or 150 rows, whichever covers more) and loads older days via a top sentinel or the "Oudere dagen tonen" button with stable scroll position (`timeline-window.ts` + test with a synthetic year); rows are memoised (`TimelineRowCard`). Capture is typable before the IndexedDB cache loads, and captures made in that window are kept (fixed a lost-note bug; `engine/notes-startup.test.ts`). `load()` is idempotent and sync waits until the cache is loaded (review findings).
- Measured in the browser (dev server, scratch DB, 3,650 then 7,300 synthetic entries, 375 px): capture textarea ready in ~0.4 s, reload to visible rows ~0.7 s, ~400 rows mounted, filter switch < 0.2 s, no console errors.
- Fixed: filter chips and day labels slid under the sticky S-Base header when scrolled (chips unreachable); they now sit below it (`use-header-offset.ts`).
- Polish, empty states and a11y: shared `EmptyState` and `Sheet` (dialog role, aria-modal, labelled, focus trap, Escape, focus return; the entry menu button gets focus back after its sheet closes); empty states on next, project meetings/deliverables, to-try list, page versions; toast is `aria-live`; `motion-safe:` on transitions and spinners.
- Leftovers done: unused `notes.capture.photo*` strings removed; capture toolbar conversions and "Maak taak" show an undo toast (undo soft-deletes the created item).
- Review of the run diff: no must-fix issues; findings 2, 3 (engine) and 1 (focus return) fixed.
- Browser check at 375×812 and 1440×900: capture, timeline, next, spaces, day, archive, trash, import, topic sheet + Escape: no console errors, no overflow, no sub-44px targets in `main`. `bun run test:all` (825 + 649) and `bun run build` pass.

Run 6 (21 Dec 05:06 – 05:35 Amsterdam):
- Vault repository still not reachable (403, a scheduled run cannot add repositories).
- Polish: visible `focus-visible` rings on all notes buttons/links (`focusRing` in `ui.tsx`); the conflict sheet opened from the entry menu returns focus to the menu button.
- Acceptance scenario 2 gap closed: photos/files captured offline are queued in a separate IndexedDB database (`sbase_notes_uploads_<userId>`, `engine/pending-uploads*.ts`, `engine/notes-uploader.ts`) and uploaded when back online, then attached through the normal store update (syncs as an ordinary change). Entry rows show a quiet "Wacht op upload" chip.
- Review of the run diff: fixed queued photos being dropped when the entry is trashed (now wait; dropped only when purged), endless retries of server-refused uploads (only network/5xx/429/401/403 retry; others show "Upload geweigerd" with "Verwijderen"), blob deleted before the entry update was persisted (now awaited; attachment kept on the record so only the update step retries), cross-tab double uploads (`navigator.locks`).
- Browser check (scratch DB) at 375×812 and 1440×900: all notes screens, no console errors, no overflow, no sub-44px targets in `main`, focus ring visible on Tab. Offline capture with a photo → online → photo attached on the timeline (desktop too). `bun run test:all` (825 + 670) passes.

Run 7 (21 Dec 06:05 – Amsterdam, final run):
- Review of `ac8fb1e`: fixed a cross-tab data-loss case (a tab whose engine didn't know an entry yet dropped another tab's queued photo). An unknown entry now means "wait"; the queue for an entry is discarded when it is purged on this device (`uploader.discardEntry`). A record being written is no longer hidden by a concurrent queue refresh. Tests added.
- Browser check (scratch DB) at 375×812 and 1440×900: offline capture with a photo → server refuses the upload (413) → "Upload geweigerd: p.jpg" chip with "Verwijderen" on the timeline; no console errors, no overflow, no sub-44px targets in `main`.
- `docs/notes-morning-report.md` written.
- `feat/notes` merged into `main` (`66ca58c`); pre-push hook (`test:all` + build) passed; deploy workflow started.

## In progress

Nothing in flight.

## Next

Nothing: the loop is finished. Known small leftovers (not blockers): files picked offline live only in memory until "Opslaan"; pending files show as name chips, not thumbnails; a queued blob for an entry purged on another device stays in local storage.

## Skipped

- Studying the owner's vault (`redluee/Mind-space`): runs 1–3 had no `add_repo` tool and GitHub access to that repository is not enabled for this scheduled task (a scheduled run cannot add repositories). The Obsidian import is built from the spec's rules only. Unblock: the owner adds `redluee/Mind-space` to the scheduled task's repositories in a new claude.ai chat, or runs the dry run on his vault and reads the report.

## Decisions

- All item types live in one `notes_items` table with a typed JSON `data` column validated per type on the server (`notes-validate.ts`); this keeps sync, versions, conflicts, deletion marks and search uniform. New fields still ship with a schema version bump (`NOTES_SCHEMA_VERSION`) and, where a column is needed, an additive migration.
- Topics and habit check-ins are items too (`topic`, `checkin` types).
- The server change number is a global autoincrement (`notes_changes.seq`); clients pull `seq > since`.
- A conflicting edit is stored as its own version (conflict=true); the item keeps the server data and gets `conflict=true` until `resolve` picks a version. An accepted edit does not clear the mark.
- Purge sends ids in an optional `purged` list in the sync response.
- Offline photos/files are queued on the device (separate IndexedDB database, so the notes cache needs no version bump) and uploaded when back online (run 6; replaces the earlier "refused offline" decision).
- Contexts: college (minor, internship), work, zzp (photography, it), private; accents college blue, work orange, zzp purple, private teal.
- GSD import: a category mapped to "project" puts all its tasks in one project; tasks without category → private. Positions are zero-padded index strings.
- Obsidian import: context from frontmatter or top-folder name heuristic; daily notes → private journal entries at noon Amsterdam; unknown `type` → Page listed under "unfit".
- Export layout: `<context|geen-context>/<type>/<slug>.md` with frontmatter; full export lists media URLs in `media.txt`.
- Run 2: a change for a missing row with `baseRevision > 0` gets result status `purged` (new status next to `rejected`).
- Run 2: purge treats a notes upload as still in use if any item of the user (current data or version history) references it, in attachments or in text.
- Run 2: Obsidian attachments go into `attachments` only for entries; other types keep a Markdown link to the stored file in their text.
- Run 2: to-try items go into the first `toTry` list; a list "Proberen" is created when none exists.
- Run 2: shortcuts are single keys outside text fields; `/` search shortcut waits for a search UI.
- Run 2: stand-up sections are stored as `## heading` + bullets in the meeting summary; other summary text is kept.
- Run 3: a shared link/text lands as an entry without home, with the last-used context; undo is a soft delete.
- Run 3: a person's item `context` follows the first of its `contexts`, so the person shows under that filter; people also match a filter through `data.contexts`.
- Run 3: entries' and pages' `topics` hold topic item ids.
- Run 3: retrying a rejected change re-sends it with its original base revision; discarding needs a connection (the server copy is fetched).
- Run 3: topic labels on timeline rows are not links (44 px rule); the topic page opens from the picker, Spaces or a page.
- Run 3: the deliverables portfolio always renders on the project page (it carries the add control); empty status groups are hidden.
- Run 4: a deliverable can be linked to an entry only when its home is a project; meetings clear `deliverableId` when their project changes.
- Run 4: the server sets `deletedAt` to its own time when an item enters the trash (the client value is ignored); a later edit keeps the original stamp; restoring clears it.
- Run 4: auto-purge runs inside sync after the request's changes, at most once an hour per user (in-memory throttle, resets on restart); a 404 from the purge endpoint counts as already purged.
- Run 4: habit "done" = any check-in (yes/no) or the day's sum ≥ target (> 0 without target); streak counts from yesterday when today is still open; completion rate only counts days since the habit was created.
- Run 4: capture's file picker accepts any file (no `capture="environment"`); recordings are named `opname-YYYYMMDD-HHMM.<ext>`; toolbar buttons convert the saved entry like the entry menu (source entry stays).
- Run 4: only notes audio/video uploads are served inline; everything else stays an attachment download.
- Run 5: the timeline window is the last 14 days or 150 rows, whichever covers more; a filter change resets it.
- Run 5: undoing "save as to-try" keeps the to-try list it may have created (harmless, and the list is where future to-try items go).
- Run 5: writes made before the offline cache loads are replayed on top of the cache; nothing is persisted and no sync runs until the cache is loaded.
- Run 7: a queued upload whose entry this tab does not know waits (another tab may not have synced it yet); it is dropped when the entry is purged on this device.
- Run 6: a queued upload for a trashed entry waits (the trash is restorable); it is dropped only once the entry is purged. A server-refused upload (4xx other than 401/403/429) is not retried and can be removed from the entry row.
