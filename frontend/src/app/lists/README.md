# Lijstjes (`/lists`)

Frontend of the lists module. Spec: `docs/lists-spec.md`. Contract: `backend/src/shared/lists.ts`, `backend/src/types/lists.ts`. All UI strings go through `t()`.

## Ownership

| Folder | Owner |
|---|---|
| `engine/`, `shared/`, `home/`, `client.tsx`, `use-lists-store.ts`, `lists-*.ts(x)`, `store-types.ts`, `actions-*.ts` | foundation (do not edit from a view) |
| `wishlist/` + `lib/lists-wishlist-lang.ts` | wishlist view |
| `checklist/` + `lib/lists-checklist-lang.ts` | checklist view |
| `collection/` + `lib/lists-collection-lang.ts` | collection view |

A view owns its folder and its lang file (already spread into `lang.ts`). Use key prefix `lists.wishlist.*`, `lists.checklist.*`, `lists.collection.*`. `lists-lang.test.ts` fails when a literal `t("lists.…")` key is not defined in one of the four lang files.

Each view folder has two entry points that the foundation imports:

- `<kind>-view.tsx`: `export function XView({ list }: { list: SList })`. Render `PageHeader`, the body, and a `FabBar` with `AddFab`. The host supplies the scroll container, width (`max-w-[640px] lg:max-w-[880px]`, padding, bottom space) and the open/close morph.
- `card-spec.tsx`: `export const xCardSpec: CardSpec` for the shared item card (see below).

## The store: `useLists()`

```ts
import { useLists } from "@/app/lists/lists-context";
const { data, index, status, error, offline, pending, busy, undo, actions } = useLists();
```

All writes are optimistic and synchronous (the row exists in `index` right after the call returns), idempotent, queued offline and replayed in order. Ids are client UUIDs. Never `await` a write.

`index` (`engine/selectors.ts`, rebuilt per snapshot, all arrays sorted by `position`):

| Selector | Returns |
|---|---|
| `lists` | all lists |
| `list(id)`, `group(id)`, `item(id)`, `option(id)`, `run(id)` | row or `undefined` |
| `groupsOf(listId)` | groups of a list |
| `itemsOf(listId)` | all items of a list |
| `itemsOf(listId, groupId)` | items in one group; `groupId` `null` = ungrouped (also items whose group was deleted) |
| `optionsOf(itemId)` | options of an item |
| `openRun(listId)`, `finishedRuns(listId)` | open run, finished runs newest first |

Other pure helpers: `engine/search.ts` `searchAll(index, query)`, `engine/previews.ts` `tilePreview(index, list)` and `quoteOfTheDay(items)`, `engine/positions.ts` `planMove`, `edgePosition`.

`status`: `"loading" | "ready" | "error"`. `offline`/`pending`: network down or ops queued. `busy`: Set of ids with a preview/upload in flight (`busy.has(id)`). `error`: translated message, shown globally by the client (`actions.clearError()`).

`actions` (`store-types.ts` has the exact types):

| Action | Notes |
|---|---|
| `createList({ name, kind, style?, color, icon })` | returns `SList`; collection defaults to style `plain` |
| `createGroup(listId, { name, schedule? })` | returns `ListGroup` |
| `createItem(listId, input)` / `createItems(listId, inputs[])` | `ItemInput`: `title`, `groupId?`, `note?`, `author?`, `url?`, `priceCents?`, `priceMaxCents?`, `status?`, `at?: "start" \| "end"` (default end). Returns the created `ListItem`(s) |
| `createOption(itemId, { title, note?, url?, priceCents? })` | returns `ListOption` |
| `patch(entity, id, patch)` | `entity` is `"lists" \| "groups" \| "items" \| "options" \| "runs"`, patch typed by `EntityPatches[entity]`. Item status changes set/clear `doneAt`; `verdict: "chosen"` reopens a chosen sibling; runs take `{ title, note, finished }` |
| `remove(entity, id)` | soft delete, pushes an undo entry (5 s, stacking) |
| `restore(entity, id, bundle)` | low-level; undo uses it. `bundleOf(data, entity, id)` in `engine/bundle.ts` |
| `move(entity, id, { afterId, beforeId })` | fractional positions among siblings, rebalances when the gap is used up |
| `moveItem(itemId, groupId \| null, move?)` | to another group (end, or at `move`) |
| `setStatus(itemId, status, withUndo = true)`, `complete(id)` (done + undo), `reopen(id)` | |
| `startRun(listId, title?)` | returns the open run or creates one |
| `finishRun(runId)` | with undo (reopens) |
| `reopenRun(runId)` | |
| `newRun(listId, title?)` | finishes the open run (if any) and starts a clean one |
| `toggleCheck(listId, itemId, checked?)` | starts a run if none is open; day follows the group schedule (`checkDay`) |
| `check(runId, itemId, day, checked)` | low-level |
| `preview(id, silent?)`, `uploadImage(id, file)`, `removeImage(id)` | `id` of an item or option; online only (resolve `false` and set `error` when offline unless `silent`) |
| `refresh()`, `clearError()` | |

Queue rules (`engine/ops.ts`): ops are `{ entity, id, kind: "put" | "delete" | "restore" | "check", body }`. Puts for the same row coalesce unless an op in between touches the same id or creates a row the new put points at. Transient failures (network, 408/425/429/5xx, another user logged in elsewhere) keep the queue; permanent ones (other 4xx) drop that op, show the error and refresh. A 401 clears the cached data but keeps the queue, which is sent after the next login of the same user.

Cache and queue live in `localStorage` per user id (`lib/offline-storage.ts`). The queue (`lib/offline-queue.ts`, shared with Todo) belongs to all tabs of the device: every op has a `key`, a tab only replaces its own ops, a new tab takes over what it finds and skips ops that another tab has sent since. Never write to the queue's storage key directly.

## UI context: `useListsUi()`

```ts
import { useListsUi } from "@/app/lists/lists-ui";
```

| Member | Use |
|---|---|
| `openItem(itemId, origin: DOMRect \| null)` | open the item card; pass the row rect (`ItemRow`'s `onOpen` gives it) |
| `openQuickAdd(request, origin?)` | `request`: `{ listId, groupId?, status?, at?, parse?, placeholder? }` |
| `openSearch()`, `openListSheet(listId \| null)`, `openGroups(listId)` | overlays (also reachable from `PageHeader`'s menu) |
| `closeList()` | back to the wall |
| `overlayOpen`, `quickAddOpen` | |

## Shared building blocks (`shared/`)

- `PageHeader({ list, actions?, subtitle? })`: back, list icon and name (the page `h1`), action slot, offline icon, `…` menu (edit list, manage groups, search).
- `FabBar({ children })` + `AddFab({ list, request? })`: fixed bottom bar with the undo button left and the add button right. `request` pre-fills the quick add (for example the active person tab as `groupId`). Focus is moved to the input synchronously on tap so the mobile keyboard opens.
- `ItemRow({ title, color, onOpen?, onComplete?, onDelete?, mode?, checked?, checkable?, leading?, trailing?, children })`: row shell. Children render in the body button. Swipe right calls `onComplete` (wave, squash, dust, collapse, then the callback), swipe left `onDelete`; a missing callback disables that side. `mode="toggle"` skips the collapse (use for checklists; pass `checked`). Put it inside `ReorderList` for long-press reorder.
- `ReorderList({ rows, onMove, render(row, state), className?, rowClassName?, label? })`: `ul`/`li` with long-press (touch) or drag (mouse) reorder; `onMove` takes `(id, { afterId, beforeId })`, pass it to `actions.move`.
- `useBurst()` (completion.tsx): `burst(rect, color)` plays the dust effect, for example for a completed run.
- `ItemCard` is mounted once by the client. Per kind, `card-spec.tsx` returns `{ features: { image, link, notes }, Before?, After? }`; `Before`/`After` get `{ item, list, color }` and render above/below the generic fields (title, image, link with preview button, notes with `LightMarkdown`). Build person, price, author, status and options UI there.
- Field parts for your own cards (also for options): `fields/ImageField({ id, imageUrl, label })`, `fields/LinkField({ id, url, onSave })`, `fields/NotesField({ value, onSave })`, `fields/TitleField({ value, onSave })`, `fields/Photo({ url, label?, className })` (background-image based, no `<img>`). `id` may be an item or option id.
- `SchedulePicker({ value, onChange })`, `scheduleLabel(schedule)`.
- `list-theme.ts`: `listColor(list)` (a CSS colour, through `readableColor` from `lib/readable-color.ts`), `tint(color, percent)`, class strings `surface`, `iconButton`, `pillButton`.
- `Chip` and `ChipCount` come from `components/motion/chip`.

## Parsers and prices (`shared/parsers.ts`, `shared/price.ts`, pure and tested)

`parseWishInput(text)` -> `{ title, url, priceCents, priceMaxCents }` (URL anywhere, trailing `€10`, `€ 10,-`, `€30 - €80`, `12,50`; a bare URL keeps the URL as title so the server preview may replace it). `parseQuoteInput(text)` -> `{ title, author }`. `titleFromUrl(url)`, `domainOf(url)`, `displayTitle(item)` (readable title while `title === url`; always render titles through it), `splitLines`. `formatPrice(cents)`, `formatRange({ min, max })`, `priceLabel(cents, maxCents)`, `parsePriceInput(text)`, `priceInputValue(cents)`. Totals: `wishTotal`, `wishPrice` from `@backend/shared/lists`.

Quick add parsing is chosen per list (`shared/quick-add-state.ts` `defaultParser`); pass `parse` in the request to override. After creating, links without a title or price trigger a silent `preview`.

## Motion

Reuse `components/motion` (see its README). Reduced motion is handled inside those helpers; for your own animations check `prefersReducedMotion()`. Tile to page morph, back morph, scroll restore and focus return are done by `home/list-host.tsx`.

## Tests

`engine/test-data.ts` has builders (`makeList`, `makeItem`, ...) with neutral data. Pure logic gets `*.test.ts` next to it; run `bun test src/app/lists` in `frontend/`.
