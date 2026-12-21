# Notes — morning report (21 Dec 2026)

## What shipped

The Notes module (`/notes`, permission key `notes`) is complete through the whole plan: Milestone 0, both imports, v0.1, v0.2 (without transcripts) and the polish pass.

- **Capture** (`/notes/capture`, also the "Vastleggen" tab): text, photo, video, files and voice recordings; typable before the offline cache has loaded. On phones a keyboard toolbar (Taak / Vraag / Proberen) sits above the on-screen keyboard.
- **Timeline** with context filter chips, swipe and long-press actions (pin, make task, question, to try, topics, archive, delete with undo), conflict picker, windowed rendering for a year or more of entries.
- **Next**, **Spaces** (projects, lists, people, pages, topics, to-try list, archive and trash links), **Day** (habits strip with statistics, journal, today's entries, two to-try picks).
- Project page with pick-up card, questions, deliverables portfolio and "Kennis"; meeting page with the weekly stand-up template; person, list, page (Markdown with versions and restore) and topic pages.
- **Copy for AI** for entries, projects, the pick-up card and the to-try list.
- **Sync**: server revisions, append-only versions, conflict marks with a picker, deletion marks, purge, offline queue with back-off, failed-changes sheet (retry or discard). Photos and files captured offline are queued on the device and uploaded when the connection is back.
- **Search**: local search offline, server full-text search (ignores accents, matches prefixes).
- **Exports**: full and AI-safe Markdown zips (`/api/notes/export/full`, `/api/notes/export/safe`) plus a nightly CLI.
- **Imports** on `/notes/import`: Get Shit Done (copy) and an Obsidian zip, each with a dry run and a report, idempotent re-runs that keep your own edits.
- Archive (`/notes/archive`) and trash (`/notes/trash`); items in the trash for more than 30 days are purged automatically.
- Android share target, desktop shortcuts (`n` capture, `1`–`5` screens, `?` toggles hints), `?next=` redirect after login so a share or shortcut survives an expired session.

Tests: 825 backend + 671 frontend; the two-device offline conflict test (Milestone 0 gate) is in `backend/src/routes/notes-sync.test.ts`.

## Deployed?

See the "Deployment" line at the bottom of this report; it is filled in by the final run when `feat/notes` was merged into `main`. The merge pushes `main`, which runs `.github/workflows/deploy.yml` (verify job, then `scripts/deploy.sh` with migrations `0060_notes.sql` and `0061_notes_import_revision.sql`, health check, rollback on failure). Check the Actions tab and `deploy-logs/` on the server.

## Turn on the `notes` permission

1. Open S-Base → **Pulse** as an admin.
2. Expand your user row and switch on the **notes** module.
3. Or on the server: `bun run db:user grant-permission <username> notes`.

The "Notes" tile then appears on the dashboard.

## Install the PWA

- **Pixel (Chrome):** open your S-Base URL, sign in through Cloudflare Access, open `/notes`, then ⋮ → **Install app** (or **Add to home screen** → Install). After installing, S-Base appears in the Android share sheet. If it doesn't, uninstall and reinstall the app once; Android only reads the share target when it installs the app.
- **Fedora (Chrome or Chromium):** open `/notes`, click the install icon in the address bar (or ⋮ → **Cast, save and share** → **Install page as app**). Firefox can't install PWAs; use a bookmark there.

## Bind `/notes/capture` to a GNOME shortcut

Settings → Keyboard → View and Customise Shortcuts → Custom Shortcuts → **+**:

- Name: `Notes capture`
- Command (Chrome): `google-chrome --app=https://<your-s-base-host>/notes/capture`
  (Chromium: `chromium-browser --app=…`; Flatpak Chrome: `flatpak run com.google.Chrome --app=…`)
- Shortcut: for example `Super+N`.

## Run the imports

Both imports run on the server, and nothing is written to the repository.

**Get Shit Done**
1. Open `/notes/import` → section Get Shit Done → **Dry run**.
2. For each GSD category, choose whether it becomes a context or a project, then read the report.
3. **Import**. Tasks show in Next; GSD keeps all of them. Running it again updates items instead of duplicating them.

**Obsidian**
1. On the PC, zip the vault folder (the folder that contains `.obsidian/`): `cd ~/path/to/vault/.. && zip -r vault.zip <vault-folder> -x '*/.obsidian/*' '*/.trash/*'`
2. Open `/notes/import` on the desktop → section Obsidian → choose `vault.zip` → **Dry run**.
3. Read the report: counts per type, the "doesn't fit" list (notes that became Pages), unreferenced attachments, and unresolved links. **This is the first time the import meets your real vault** (see Skipped), so read this report before importing.
4. **Import**. Re-running after an adjustment updates instead of duplicating, and keeps edits you made in Notes in the meantime (they are reported as "changed by you").

## Nightly Markdown export and backups

The CLI writes both exports (`full` and `safe`) to `NOTES_BACKUP_DIR` (default `<db dir>/backups`). Example systemd units on the server:

```ini
# /etc/systemd/system/sbase-notes-export.service
[Unit]
Description=S-Base Notes Markdown export
[Service]
Type=oneshot
WorkingDirectory=/path/to/S-Base/backend
Environment=NOTES_BACKUP_DIR=/path/to/backups/notes
ExecStart=/home/<user>/.bun/bin/bun run src/scripts/notes-export.ts

# /etc/systemd/system/sbase-notes-export.timer
[Unit]
Description=Nightly S-Base Notes export
[Timer]
OnCalendar=*-*-* 03:30:00
Persistent=true
[Install]
WantedBy=timers.target
```

Then run `sudo systemctl daemon-reload && sudo systemctl enable --now sbase-notes-export.timer`. Notes media live in `backend/uploads/notes_*`; make sure your existing database backup also covers that directory.

## Acceptance checklist

- [ ] 1. Two devices edit the same item offline, sync, both versions visible with a conflict mark (automated test passes; try it by hand on phone + PC if you like).
- [ ] 2. On the Pixel: open the installed PWA, turn on airplane mode, capture text with a photo, turn airplane mode off, and find it on the desktop timeline within a minute. While offline the row shows "Wacht op upload".
- [ ] 3. Share a link from another Android app to S-Base; it lands as an entry (toast with undo).
- [ ] 4. In a meeting entry, make a task from a line; it shows on the project's pick-up card and in Next.
- [ ] 5. GSD import: dry run, confirm, tasks in Next; GSD still shows them.
- [ ] 6. Upload the zipped vault, read the dry-run report, import, find a note through search.
- [ ] 7. Mark an entry private; it is in `/api/notes/export/full` and missing from `/api/notes/export/safe`.
- [ ] 8. Copy a project for AI and paste readable Markdown.

Also worth a phone check (not testable from the cloud): the keyboard toolbar above the on-screen keyboard, the voice recorder (microphone permission), and video/audio playback of notes attachments.

## Skipped

- **Studying your real vault.** The `redluee/Mind-space` repository was never reachable from the scheduled runs (they cannot add repositories). The Obsidian import follows the spec's rules and was tested only on synthetic vaults. Your dry run in step 6 is the real test; if the report shows something mapped wrongly, describe the pattern (not the content) in a new chat and the rules can be adjusted.
- Transcripts, Gemini, MCP connector, Review screen, Google Calendar and the shared grocery list are out of scope per the spec.

Small known leftovers (not blockers):
- Files you pick while offline stay only in memory until you tap "Opslaan"; pending files show as name chips, not thumbnails.
- If an entry with a queued photo is purged on *another* device before this device uploads it, the queued blob stays in this browser's storage (invisible, harmless).

## Decisions

All decisions taken during the night are listed with their run in `docs/notes-progress.md` under "Decisions". Highlights:
- All item types live in one `notes_items` table with a typed JSON `data` column validated per type; this keeps sync, versions, conflicts and search uniform.
- A conflicting edit is stored as its own version, and the item keeps the server copy until you pick one.
- Contexts: college (minor, internship), work, zzp (photography, it), private.
- Obsidian: daily notes become private journal entries at noon Amsterdam; unknown types become Pages and are listed as "doesn't fit".
- The trash period is counted on the server clock; auto-purge runs at most hourly per user, after a sync's changes.
- Only notes audio and video are served inline (with byte ranges); all other uploads stay downloads.

## Deployment

`feat/notes` was merged into `main` at about 06:25 Amsterdam (merge commit `66ca58c`) after `test:all` and the production build passed in the pre-push hook, the review findings were fixed and the browser check passed at both widths. Pushing `main` started the "Deploy Production" workflow; at 06:40 Amsterdam its "Verify on a clean install" job had passed, but the "Update S-Base on Production Server" job was still **queued, waiting for the self-hosted runner on the server** (the runner seemed offline or busy). If Notes isn't live yet, check that the GitHub Actions runner service is running on the server (`systemctl status 'actions.runner.*'`); the queued job starts by itself once it is. If it expired instead, re-run the workflow from the Actions tab. Afterwards check `deploy-logs/` on the server.
