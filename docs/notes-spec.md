# Notes — module spec

Personal notes app that replaces an Obsidian vault used for college, work, the ZZP business and private life. It fixes two problems: information gets lost, and structure drifts over time. Everything you capture is an entry on one timeline; fixed types give entries a home without forcing you to sort.

Source: the "Notes app concept" design doc (20 Dec 2026). This file is the build spec for S-Base; where S-Base already decides something (auth, hosting, uploads, backups), S-Base wins.

## Identity

- Route `/notes`, permission key `notes`, module name "Notities". All UI Dutch via `t()`; backend English, keys only.
- Per user; no sharing.
- Look: S-Base `DESIGN.md` (pitch black, tonal cards). Accent colours for contexts and chips: blue #2979ff, teal #00e3a4, green #76ff03, yellow #ffeb3b, orange #ff9f1c, red #ff4757, purple #aa00ff.
- No notifications. The app shows what matters when you open it.
- Speed: the capture screen is usable within 1 second of opening; the timeline scrolls smoothly with a year of entries on a Pixel 9a.

## Adaptations to S-Base (decided for this build)

- **Client:** the S-Base PWA (Next.js), installable on Android and on Fedora (own window in the taskbar). No Flutter.
- **Access:** S-Base session auth behind Cloudflare Access, like every module. The design doc's Tailscale-only API and per-device tokens are replaced by this.
- **Offline:** cached data and a mutation queue in IndexedDB, following the `todo` module's engine/transport/offline pattern (`frontend/src/app/todo/todo-engine.ts`, `todo-transport.ts`, `offline-todo.ts`).
- **No AI inside the app:** no Claude, Gemini or connector calls. The connector is not built. Whisper transcription is out of scope for now.

## Contexts

College (subcategories: minor, internship), Work (the employer), ZZP (subcategories: Photography, IT) and Private. Most items have one context; a person can have several; journal entries have none.

## Types and fields

Fields on every item: id made on the client (UUID), type, createdAt, updatedAt, revision, context, subcategory, private flag, archivedAt, deletedAt.

| Type | Fields |
|---|---|
| Entry | Text (light Markdown); attachments (photo, video, link, file or recording; file hash, size, link preview); home (optional: one project, meeting, person or list); topics; pinned; journal flag |
| Page | Title, body (Markdown), project (optional), topics; every saved version kept |
| Project | Name, goal, status (active, paused, done), start date, end date (optional), pinned as filter |
| Task | Title, notes, project, position (fractional), due date (day only, optional), doneAt, source entry or meeting |
| Question | Text, state (open, answered, dropped), answering entry (optional), project, source entry, lastTouched |
| Meeting | Title, date and time (entered by hand), kind (normal or stand-up), project, people, preparation, summary, follow-up questions; its notes are entries |
| Person | Name, how you know them, birthday (optional), contact details, notes; for clients also needs and plan |
| List | Name, kind (to try, groceries, wishlist, other) |
| List item | Text, link or attachment (optional), for whom (wishlists), project (optional), doneAt, source entry |
| Habit | Name, kind (yes/no or number), unit, daily target (optional); check-ins with date and value |
| Deliverable | Name, project, status (not started, draft, feedback, done), deadline, Google Doc link, feedback entries (date, from whom), linked sources |

Topics are labels from a list you manage. Entries and pages carry several; a topic page shows everything with that label across projects.

**Inheritance:** tasks, entries, pages and list items inherit context and the private flag from their project or list; override per item. An entry without a home gets the context of the active filter, or under All the context used last. Journal entries (written from Day) are private by default.

**Archive, delete, purge:** archive hides from views and chips, search still finds it, one tap restores. Delete moves to a 30-day trash on every device; history stays. Purge removes the item with all versions and files.

**Structure changes:** field changes ship as Drizzle migrations. A client older than the server schema can read but refuses to write until it reloads.

## Screens

- **Capture:** one tap, any form (text, photo, link, file, recording) from the phone button, Android "Share to" (manifest `share_target`) or a desktop shortcut. Ready within 1 second.
- **Timeline:** every entry, finished task and meeting, grouped per day, newest at the bottom like a chat. Filter chips on top: All, the four contexts, No home, up to five pinned projects; one tap switches, the last filter is remembered; on the phone swipe between pinned filters.
- **Next:** what is waiting now in one context: the next meeting with its preparation, the top task of each project, projects where nothing changed for 14 days, ideas from the to-try list. Opens in the context used last. Functionally modelled on Get Shit Done (`/todo`): borrow its row, check, reorder and quick-add patterns; the two modules stay separate.
- **Spaces:** browse and edit projects, people, courses, lists and pages by context (phone: projects and lists first).
- **Project page:** opens with a pick-up card (next step = top task and when it was written; last entry and how long ago; open tasks and questions; pinned entries), then the thread with a "since your last visit" marker, older weeks folded to the first line of each entry. Includes a Knowledge part (pinned entries and pages) and, when present, the deliverables portfolio.
- **Day:** today's entries, a habit strip ticked with one tap, a quick journal entry, two random open to-try items. A daily note is never required.
- Phone shows Capture, Timeline, Next, Spaces and Day with fewer controls. Desktop has all screens, works fully by keyboard with toggleable shortcut hints, and has a capture URL (`/notes/capture`) to bind to a GNOME keyboard shortcut.

## Actions

Any line or entry becomes a task, a question or something to try in one tap, without special characters: long-press on the phone (plus a toolbar above the keyboard), a shortcut on desktop.

- **Make task:** a real task in the project, linked to the entry it came from.
- **Question:** open, answered or dropped; rewording keeps history; untouched for 30 days folds into a "quiet" group.
- **To try:** becomes a to-try list item; works for any entry, also private ones outside projects.
- **Pin:** keeps an entry on the pick-up card.
- **Copy for AI:** every entry, page, project and pick-up card copies clean Markdown to the clipboard (title, context, linked entries, open tasks). "Copy to-try list" copies the open to-try items. Works on private items because the user sends them.
- **Weekly stand-up:** a meeting template (did last week, will do next week, stuck on, how to solve). On open it proposes tasks finished in the last 7 days, top tasks and open questions; accept, edit or drop each; copy the result.
- **Deliverables:** status, deadline, Google Doc link, feedback; entries, pages, questions and meetings link to a deliverable; the portfolio view lists them by status. No fixed list.

## Sync, history and conflicts

- The server numbers every accepted change; a client asks for changes after the last number it saw (clocks don't matter).
- A client sends an edit with the revision it started from. If the server has a newer revision, both versions are kept and the item is marked as a conflict to pick. Every edit is stored as a new version, append-only, no merging.
- Deletions sync as marks.
- Media uploads in the background via `saveUpload` (prefix `notes`), resume after a broken connection, and skip files the server already has (same hash). The client keeps thumbnails and recent files.

## Search

Server SQLite FTS5 over titles, entry text, page bodies (Dutch and English). Offline: search over the cached items in IndexedDB. No AI.

## Exports and backups

- S-Base's existing database backups cover the data; media files must be included in or next to them.
- Nightly Markdown exports in folders by context and type, both under the backup directory: a full one (with private items) and an AI-safe one (without private items).

## Imports (one-time, repeatable until right)

Both imports run on the server, are idempotent (source ids are recorded, a re-run updates instead of duplicating), have a dry run that shows what maps to what and what does not fit, and never commit any imported data to the repository.

- **Get Shit Done:** copy (not move) the user's `todo` categories, projects, tasks, subtasks and completed tasks. GSD categories become contexts or projects by a mapping the user confirms in the dry run; tasks keep order, due date, flag (as pinned), notes and subtasks (as task notes checklist); completed tasks keep doneAt. GSD stays untouched.
- **Obsidian vault:** the user uploads a zip of the vault on the desktop import page. Deterministic rules: frontmatter keys matched case-insensitively (`Type`/`type`, `Created`/`created`, `Tags`/`tags`, `Status`/`status`); daily notes (filename `YYYY-MM-DD`) become private journal entries on that day; open `- [ ]` checkboxes become tasks linked to their source; notes typed as meeting, person or project become those types; other notes become Pages; tags become topics; images and files become attachments; `[[wikilinks]]` resolve to links between the imported items where possible. Notes that fit no type land as Pages and are listed in the report, because that list tests how modular the types are.

## Out of scope for now

Whisper transcripts, Gemini, the MCP connector, the Review screen, Google Calendar, a shared grocery list.

## Acceptance scenarios

1. Two devices edit the same item offline, sync, and both versions are visible with a conflict mark (automated test, Milestone 0 gate).
2. On the phone: open the installed PWA, capture text with a photo while offline, go online, find it on the desktop timeline within a minute.
3. Share a link from another Android app to Notes; it lands as an entry.
4. Make a task from a line in a meeting entry; it shows on the project's pick-up card and in Next.
5. Run the GSD import dry run, confirm, and see the tasks in Next; GSD still shows them too.
6. Upload a zipped vault, read the dry-run report, import, and find a note through search.
7. Mark an entry private; it is in the full export and missing from the AI-safe export.
8. Copy a project for AI and paste readable Markdown.
