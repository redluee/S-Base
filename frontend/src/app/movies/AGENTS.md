# Frontend Movies Module Guide

Spec: `docs/movies-spec.md`. Design: `DESIGN.md` in this folder (finance visual language, `mov-*` tokens from `movies.css`). Join classes with `cx()` from `ui.tsx`. Never import from `app/finance`.

## Routes

- `/movies?tab=voor-jou|watchlist|gezien|favorieten`: one page. `page.tsx` fetches `/movies/status` on the server, `client.tsx` holds the shell.
- `/movies/movie/[tconst]`: detail. `page.tsx` rejects invalid ids with `notFound()` and wraps the fetch in `notFoundOn404`.

## Shell (`client.tsx`, foundation)

Owns: tab state (`movie-tabs.ts`, pushState + slide), the status (`/movies/status`: catalogue info, `tmdb`, counts), the `revision` counter, the search/log sheet, the mobile `BottomNav` and the desktop `Sidebar` (`nav.tsx`), and the catalogue-missing state (`status.catalog === null`). Screens get `MoviesScreenProps` (`screen-types.ts`):

| Prop | Meaning |
|---|---|
| `status` | latest `MovieStatus` |
| `revision` | bumped after any library mutation; refetch your data when it changes |
| `onChanged()` | call after a mutation: bumps `revision` and reloads the status counts |
| `openLog(movie?)` | opens the sheet titled "Gezien loggen"; with a movie it starts on the form step |
| `openSearch()` | opens the same sheet titled "Zoeken" (search step) |
| `goTo(tab)` | switch tab |

Each screen renders its own `ScreenHeader` (eyebrow, h1, meta, search via `onSearch={openSearch}`, "+" via `onLog={() => openLog()}`) and its own sheets.

There is one search UI (`movie-search.tsx`) and one log flow: the search sheet lists results with a Watchlist toggle (optimistic `PUT entry`) and "Gezien", which shows the log form in the same sheet with a way back to the results. Saving a movie picked from the results goes back to the results (query, loaded pages and scroll kept, the row now marked Gezien); saving from a detail page closes the sheet. Both show a toast (`toast.tsx`, a `role="status"` live region); there is no success step.

## Files and ownership

| File | Exports | Owner |
|---|---|---|
| `movies.css`, `DESIGN.md`, `layout.tsx`, `page.tsx`, `client.tsx`, `nav.tsx`, `movie-tabs.ts`, `screen-types.ts` | shell | foundation |
| `ui.tsx` | `Action`, `RoundButton`, `Field`, `Select`, `Notice`, `ScreenTitle`, `EmptyNote`, `ScreenHeader`, `PlusDisc`, `cx`, `panel`, `inputClass`, `fieldLabelClass` | foundation |
| `segmented.tsx`, `sheet.tsx` | `Segmented`; `Sheet` (same API as finance). `usePress`, `mergePress` and `useReducedMotion` come from `@/components/motion/` | foundation |
| `movie-art.tsx`, `movie-image.ts`, `art-seed.ts` | `MovieArt({ movie, variant: "poster" \| "banner", size?, alt?, className })`; `movieImageUrl`; `artSeed`, `hashString` | foundation |
| `movie/[tconst]/page.tsx`, `movie/[tconst]/detail-client.tsx` | `MovieDetailClient({ movie })` | slice A |
| `detail-streaming.tsx` | `DetailStreaming({ streaming })`: "Te streamen op" row on the detail page (subscription services, NL, JustWatch credit) | streaming |
| `movie-search.tsx` | `MovieSearch({ onLog, onChanged?, updates? })` (`updates`: `SearchRowUpdates` from the sheet after a logged watch): debounced search over `/movies/search`, rows with Watchlist / Gezien, more on scroll | slice A |
| `log-sheet.tsx` | `LogSheet({ open, onClose, movie?, favourite?, intent?, onLogged(state, movie), onChanged? })`, `LogStep`, `LogIntent`; owns the toast | slice B |
| `log-form.tsx` | `LogForm({ movie, initialFavourite?, onBack?, onSaved(state), whenRef? })`; the Favoriet toggle is sent with the watch only when changed | slice B |
| `toast.tsx` | `useToast()`, `Toast({ toast })` | slice B |
| `watchlist.tsx`, `gezien.tsx` | `Watchlist`, `Gezien` (`MoviesScreenProps`) | slice B |
| `favourites.tsx` | `FavouritesRow` (poster row on Gezien, "Alles" opens the tab), `Favorieten` (the `favorieten` tab) | slice B |
| `rating-dots.tsx` | `RatingDots({ rating })` | slice B |
| `infinite-list.ts`, `use-infinite-list.ts`, `load-more.tsx` | `appendUnique`, `canLoadMore`, `staggerIndex`; `useInfiniteList({ source, first, firstHasMore, loadPage, keyOf, memoryKey? })` (IntersectionObserver sentinel, 400px margin, ignores stale pages); `LoadMore({ list })` (sentinel, loading row, retry, visually hidden "Meer laden" button) | foundation |
| `screen-memory.ts` | `recall`, `remember`, `sameOrNext` (keeps object identity when a refetch changed nothing), `markScroll` / `pendingScroll` / `clearScroll`, `shouldRestore`. Module-scope memory so Back from a detail page paints the same data, extra pages and scroll position: screens pass a `memoryKey` to `useLibraryQuery` / `useInfiniteList`, the shell marks the scroll position on any click on a `/movies/movie/` link and restores it after a Back (popstate). `markScroll` also saves everything in `sessionStorage` per user, and `loadSavedScreen` reads it back when the page was loaded again in between | foundation |
| `verborgen.tsx` | `Verborgen({ open, onClose, onChanged })` (sheet, opened from Gezien) | slice B |
| `swipe-row.tsx` | `SwipeRow({ children, onSwipeLeft?, onSwipeRight?, leftLabel?, rightLabel?, disabled?, className? })` | slice B |
| `voor-jou.tsx` | `VoorJou` (`MoviesScreenProps`) | slice C |
| `onboarding.tsx` | `Onboarding({ open, onClose, onChanged })` | slice C |
| `match-ring.tsx` | `MatchRing({ percent, size?: "sm" \| "lg", className? })` | slice C |
| `rec-meta.ts`, `rec-shared.tsx` | `recMeta(movie, withDirector?)`; `recHref`, `useCountUp`, `SaveButton`, icons | slice C |

Pure helpers get a `*.test.ts` next to them (`art-seed.test.ts`, `movie-tabs.test.ts`, …).

## API and translations

- Client: `moviesApi` from `@/lib/api/movies` (server: `serverApi.movies`). Types come from `@backend/types/movies`, shared rules (`tmdbImageUrl`, `formatRuntime`, `isValidRating`, `isValidWatchDate`, `WATCHLIST_SORTS`, `STATS_PERIODS`, limits) from `@backend/shared/movies`.
- `DELETE /movies/watches/:id` and `DELETE /movies/movie/:tconst/dismiss` answer `{ entry: MovieEntryState | null }`.
- Paged lists: `/movies/recommendations` (`offset`, `listId`, `hasMore`; send back the `listId` of the first page so later pages come from the same ranked list), `/movies/search` (`{ items, hasMore }`, `offset`) and `/movies/watched` (`offset`, `total`) load more on scroll through `useInfiniteList`. Watchlist and favourites are not paged.
- Strings: `lib/movies-lang.ts`, one section per owner (`// --- shell ---`, `// --- catalogue (slice A) ---`, `// --- library (slice B) ---`, `// --- recommendations (slice C) ---`). Add keys only in your own section. Backend error keys (`movies.*`) are in the shell section.

## Rules

- Anything `position: fixed` portals to `document.body` with `data-mov=""` and `font-mov-sans` (see `sheet.tsx`), unless it sits outside the animated screen wrapper like the nav.
- JS-driven animations check `useReducedMotion()`.
- Images only through `MovieArt`.
