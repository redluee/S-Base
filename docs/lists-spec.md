# Lijstjes — module spec

A home for every list that is not a task: wishes, checklists you reuse, and collections. Tasks stay in Todo, films in Filmavond.

## Identity

- Name "Lijstjes", route `/lists`, permission key `lists`. All UI Dutch via `t()` (`lib/lists-lang.ts`).
- Lists are private per user. Signal Panel design (`DESIGN.md`), Todo's motion language. Each list has a colour and icon from Todo's palettes (`TODO_COLORS`, `TODO_ICONS`).

## Contract

Rules: `backend/src/shared/lists.ts`. Types: `backend/src/types/lists.ts`. Both are fixed; propose changes instead of silently diverging.

Ids are UUIDs made by the client, so every write is idempotent and can be replayed offline without id remapping.

| Call | Meaning |
|---|---|
| `GET /api/lists` | `ListsSnapshot`, everything not deleted, sorted by position; the runs hold open runs plus the 50 newest finished per list |
| `PUT /api/lists/:entity/:id` | upsert. Entity `lists`, `groups`, `items`, `options` or `runs`. Existing row: patch the given fields. Missing row: create; requires name+kind (list), listId+name (group), listId+title (item), itemId+title (option), listId (run). Returns the entity in the snapshot shape |
| `DELETE /api/lists/:entity/:id` | soft delete, idempotent. `{ success: true }` |
| `POST /api/lists/:entity/:id/restore` | undo a soft delete, returns the entity |
| `PUT /api/lists/runs/:id/checks` | `{ itemId, day, checked }`, idempotent, returns the run |
| `POST /api/lists/items/:id/preview`, `/options/:id/preview` | read the page behind the saved URL, fill only empty fields (price, image; title only when it still equals the URL), return the item |
| `POST` / `DELETE /api/lists/items/:id/image`, `/options/:id/image` | multipart `file` upload (images, 10 MB) / remove image, returns the item |

- Ownership: every row resolves to a list of the user; someone else's id is `NotFoundError`, also on create with a taken id. A groupId must belong to the same list. `kind` never changes after creation. A deleted parent hides its children.
- `status` done sets `doneAt`, any other status clears it. Choosing an option (`verdict: chosen`) turns a previously chosen sibling back to `open`; it does not complete the wish.
- Finishing a run stores a `snapshot` of group names, item titles and checks, so history survives later edits. A finished run rejects checks (`ConflictError`); `finished: false` reopens it and drops the snapshot. A list has at most one open run: creating a second is a `ConflictError`.
- `day` is `""` for `always` groups, else a date (`YYYY-MM-DD`), so daily and weekday sections start fresh every day.
- Deleting a group keeps its items (`groupId` null); restoring it does not have to bring them back. An item that was deleted before its group goes back into the group when both are restored.

### Link preview safety

Only http(s) on ports 80/443. Resolve the host and refuse when any address is private, loopback, link-local, CGNAT (100.64/10), multicast, unspecified, IPv6 ULA or an IPv4-mapped form of those. Redirects are followed by hand (max 5), each hop checked again. 8 s total, 3 MB HTML, 8 MB image, image content types only (no SVG). No cookies, a generic User-Agent, no user data. Read JSON-LD `Product`/`offers`, then `og:`/`product:` meta, then `<title>`. Only EUR prices. A blocked or failed page is `AppError(502, "lists.previewFailed")` and changes nothing.

## Home: the wall

- Two columns on mobile, three or four on desktop; tiles with varying height by content (masonry feel), drag to reorder (long press).
- A tile is Dark Slate with the list's icon in its colour, the name, and a live preview by kind:
  - wishlist: number of open wishes only (no prices or photos).
  - checklist: progress ring for the open run (or today's due items) and the next unchecked item.
  - collection: `quotes` a rotating quote (one per day), `stages` the busy items, `links`/`plain` the count and first items.
- Tapping morphs the tile into the list page; back morphs into the tile. URL is `/lists?list=<id>` through the history API, so the back button works and everything opens offline.
- Search (icon, `/` on desktop) over all lists, groups, items, notes, authors and options, grouped by list.
- Add button bottom right: new list, starting with three illustrated kind choices, then name, colour, icon.

## Wishlist

- Person tabs (groups) as chips with "Alles"; the header shows the total for the selection as a rolling number, with the count of unpriced wishes.
- Wish row: photo when there is one (no placeholder icon), title, domain, price (range), "3 opties" when it has options. Swipe right = gekregen/gekocht (done, with the completion animation), swipe left = delete.
- Wish card (morphs open): photo, title, price or range, link, person, notes (light markdown; holds the requirements), and options. Options sit side by side in a horizontally scrolling comparison: photo, title, price, note, link, verdict. Choosing one lifts it and dims the rest; rejected ones are struck through and sink to the end.
- Done wishes collapse under "Gekregen" at the bottom.

## Checklist

- Groups are sections with a schedule: altijd, elke dag, or a weekday. The page opens on what is due today; other weekdays are collapsed under "Later deze week".
- Ticking starts a run by itself. Progress ring in the header; a completed section plays a wave; a completed run plays the full dust burst and offers "Afronden".
- A run has an optional title (customer) and a notes field. "Nieuwe ronde" finishes the current one and starts clean.
- "Eerdere rondes" lists finished runs with date, title, score, notes and the stored snapshot; copy as text.
- Editing the template (add, rename, reorder, delete, schedule) happens in an edit mode.

## Collection

- `plain`: items under group headings; tick to mark done (bucket list).
- `stages`: three segments, open / busy / done ("Wil ik", "Bezig", "Klaar"); swipe moves to the next stage; author shown. A busy item has an optional page number ("Gebleven op pagina") in its card, shown in the row; the value is kept but hidden in the other stages.
- `links`: favicon-free rows with domain; tap opens in a new tab, long press reorders, a chevron opens the card.
- `quotes`: typographic cards; tapping opens the reader: full screen on black, one quote at a time with large text scaled to length, author below, swipe or arrow keys to move, shuffle, copy.

## Shared behaviour

- **Quick add**: a sheet that stays open; Enter chains. Pasting a URL turns into title + link: the item appears at once and the preview fills in when it arrives. A trailing price ("Broodrooster €45", "€30 - €80") is parsed out of the title. For quotes, `quote - author` splits. Pasting several lines adds one item per line, after showing the count.
- **Undo**: delete and complete, 5 s, stacking, bottom left.
- **Offline**: the last snapshot is cached per user; writes queue and replay in order; last write wins per field. Unsent changes of all tabs are kept, also when the session expires; the same user sends them after logging in again. Preview and image upload need a connection. Cloud-off icon while offline or pending.
- **Motion**: reduced motion replaces morphs, waves and dust by fades. Tap targets 44×44. Focus returns to the origin when an overlay closes.
- **Desktop**: `N` quick add, `/` search, `Esc` back.
