# Movies module: spec

Module key `movies`, route `/movies`, permission `movies`, alias "Filmavond". Per-user. The module keeps track of watched movies (rewatches, an optional 1–5 rating, notes), a watchlist, and "not interested" picks, and recommends unseen movies with a content-based scorer written in plain TypeScript. **No new npm dependencies** on either side.

Design reference: `docs/movies-design/*.dc.html`, an export of the user's Claude Design concept: For You, Detail, Log sheet, Watchlist, Watched + stats, and a desktop layout. It uses the same visual language as the finance module (`frontend/src/app/finance/DESIGN.md`: colours `#0E1211`/`#161C1B`/`#1F2725`, accent `#00E3A4`, Inter + Space Grotesk, soft shapes, springy press). Treat those files as a visual reference only. The UI copy is translated to Dutch through `t()`.

## 1. Data sources

| Source | What | How |
|---|---|---|
| IMDb non-commercial datasets (`https://datasets.imdbws.com/`) | the catalogue: movies, years, runtimes, genres, ratings and votes, directors, writers, top-billed cast | `bun run --cwd backend movies:import` streams the `.tsv.gz` files with `fetch` + `DecompressionStream("gzip")` + `TextDecoderStream` and never loads a whole file into memory |
| TMDB API v3 (`https://api.themoviedb.org/3`) | one image per movie (the backdrop, falling back to the poster), the English title, the overview ("Verhaal"), the original language | `GET /find/{tconst}?external_source=imdb_id&language=en-US`, with plain `fetch` |

- **TMDB credentials.** `TMDB_API_KEY` (a v3 key, sent as the `api_key` query parameter) or `TMDB_READ_ACCESS_TOKEN` (a v4 bearer token). Without either, the module works fully, but it shows art fallbacks and no overview.
- **TMDB attribution.** Removed at the user's request: the module no longer shows a TMDB attribution (it used to sit in the Gezien footer and the desktop sidebar).
- **Images.** Hotlinked from `https://image.tmdb.org/t/p/{size}{path}`. Nothing is stored on our server.
- **Licences.** IMDb data is for personal, non-commercial use only. Never commit dumps or the catalogue.

## 2. Storage

### 2a. Catalogue: `movies-catalog.db`

- **Location.** The repo root by default. Override it with `MOVIES_CATALOG_PATH`. It is gitignored, together with `*.db.tmp`.
- **Lifecycle.** The catalogue can be rebuilt at any time. It is opened read-mostly with `bun:sqlite` and gets its own Drizzle instance. The table definitions live in `backend/src/modules/movies/catalog-schema.ts`, outside `drizzle.config.ts`. The import creates the tables with DDL. `meta.schema_version` guards compatibility.

```
movies        (tconst TEXT PK, title TEXT, original_title TEXT, year INT, runtime INT NULL,
               imdb_rating REAL NULL, imdb_votes INT)
movie_genres  (tconst, genre)                         PK(tconst, genre); index(genre)
people        (nconst TEXT PK, name TEXT)
movie_people  (tconst, nconst, role TEXT CHECK(role IN ('director','writer','actor')), ordering INT)
              index(nconst), index(tconst)
movies_fts    FTS5(title, original_title, title_en, content='', tokenize="unicode61 remove_diacritics 2")
              rowid-joined to movies via a mapping table, or contentless with tconst UNINDEXED
movie_media   (tconst TEXT PK, tmdb_id INT NULL, title_en TEXT NULL, overview TEXT NULL,
               language TEXT NULL, backdrop_path TEXT NULL, poster_path TEXT NULL,
               status TEXT CHECK(status IN ('found','missing','error')), checked_at INT)
meta          (key TEXT PK, value TEXT)   -- schema_version, imported_at, counts, thresholds
```

**Import pipeline:**
1. `title.basics`: keep rows with `titleType = movie`, `isAdult = 0`, a year, and `numVotes ≥ CATALOG_MIN_VOTES`. This takes two passes: ratings first, into a `Map<tconst, {rating, votes}>`.
2. `title.crew` gives the directors and writers.
3. `title.principals` gives the cast: categories `actor`/`actress` with `ordering ≤ 6`, limited to the kept movies.
4. `name.basics` is streamed and keeps only referenced `nconst`s.
5. Build into `movies-catalog.db.tmp`.
6. Copy `movie_media` over from the old catalogue, if it exists: `ATTACH` + `INSERT … SELECT`. This way TMDB lookups survive rebuilds.
7. Fill FTS from `title`/`original_title`/`title_en`, then run `ANALYZE` and check the counts (abort if there are fewer than 1000 movies).
8. `rename` the tmp file over the live one.
9. Print the counts and the duration.

**Parsing details:** `\N` means null. Genres are a comma list. Parse as plain TSV with no quoting; IMDb rows never quote.

**Reopen on change.** `MoviesCatalog` remembers the file's mtime and reopens the connection when it changes, at most once per 30 s. If the file is missing, `status` reports `catalog: null`, and endpoints that need it throw `new AppError(503, "movies.catalogMissing")`.

**Media enrichment (`movies-media.ts`):**
- **Lazy, on detail.** Await TMDB for at most 3 s on a cache miss. On failure, return the movie without media; the failure must never break the request.
- **Lazy, on lists** (recommendations, watchlist, watched, search). Return immediately. Queue the missing `tconst`s for a background fetch (deduplicated, concurrency 4) so that the next load has images.
- **Bulk.** `bun run --cwd backend movies:media [--limit 10000]` enriches the most-voted movies that have not been checked yet. Rate limit: 40 req/s at most, concurrency 8, honour `429 Retry-After`.
- **Rechecks.** `missing` rows are rechecked after 30 days, `error` rows after 1 day.
- **Testability.** The TMDB client takes an injectable `fetch`. Tests never hit the network.

### 2b. User data: `sbase.db` (Drizzle schema `backend/src/db/schema/movies.ts` + one additive migration `0058_…`)

```
movie_entries  id PK, user_id FK users ON DELETE CASCADE, tconst TEXT NOT NULL,
               title TEXT NOT NULL, year INT NULL,            -- snapshot, so a movie dropped from the catalogue still shows
               rating INT NULL CHECK(rating BETWEEN 1 AND 5),
               on_watchlist INT NOT NULL DEFAULT 0, watchlist_added_at INT NULL,
               dismissed_at INT NULL,
               favourite_at INT NULL,                         -- migration 0059; only for watched movies
               created_at INT NOT NULL, updated_at INT NOT NULL,
               UNIQUE(user_id, tconst); index(user_id)
movie_watches  id PK, entry_id FK movie_entries ON DELETE CASCADE,
               watched_on TEXT NULL,                          -- 'YYYY-MM-DD' or NULL = "ooit gezien"
               note TEXT NULL (≤ 500), created_at INT NOT NULL; index(entry_id)
```

**Rules:**
- **Watched** means the entry has at least one watch. A **rewatch** is any watch after the first.
- **Logging a watch** sets `on_watchlist = 0` and `dismissed_at = NULL`. It can set the rating in the same call.
- **Dismissing** a watched movie is not allowed: `ValidationError("movies.cannotDismissWatched")`. Dismissing sets `on_watchlist = 0`.
- **Deleting the last watch** keeps the entry, including its rating. The movie returns to "not watched". An entry left with nothing (no watches, not on the watchlist, not dismissed, no rating) is deleted.
- **Ownership.** Every route reads and writes only the current user's rows. Another user's watch or entry id is a 404.

## 3. Shared rules: `backend/src/shared/movies.ts`

Pure and framework-free, imported by the frontend:

```ts
MOVIE_RATING_MIN = 1, MOVIE_RATING_MAX = 5
MOVIE_NOTE_MAX = 500
CATALOG_MIN_VOTES = 500          // searchable catalogue
RECOMMEND_MIN_VOTES = 5000       // candidates for recommendations
COLD_START_MIN_SIGNALS = 5       // watched + dismissed below this → cold start
RECOMMENDATION_LIMIT = 30
WATCHLIST_SORTS = ["added", "match", "runtime"] as const
STATS_PERIODS = ["year", "all"] as const
isValidRating(), isValidTconst(/^tt\d{7,9}$/), tmdbImageUrl(path, size: "w342"|"w780"|"w1280")
formatRuntime(minutes) -> "2u 4m"
```

## 4. API contract (`backend/src/types/movies.ts`, routes in `backend/src/routes/movies.ts`, all under `/api/movies`, permission `movies`)

Types: derive them from the schema and service types where possible.

```ts
MovieSummary  { tconst, title /* English if known, else IMDb primary */, originalTitle, year, runtime, genres: string[],
                directors: string[], imdbRating, imdbVotes, backdropPath, posterPath }
MovieEntryState { rating: number|null, onWatchlist, watchlistAddedAt, dismissed: boolean,
                  watches: { id, watchedOn: string|null, note: string|null, createdAt }[] }
MovieDetail   MovieSummary & { overview, language, writers: string[], cast: string[] /* top 6 */,
                entry: MovieEntryState|null, match: MovieMatch|null }
MovieMatch    { percent: number /* 1–99 */ }   // no reasons: the user chose to show only the match %
Recommendation { movie: MovieSummary, match: MovieMatch }
```

Recommendations carry no reasons (a user decision after the first review): the UI shows only the match percentage.

| Method & path | Body / query | Returns |
|---|---|---|
| `GET /status` | none | `{ catalog: { importedAt, movies, schemaVersion } \| null, tmdb: boolean, counts: { watched, watchlist, hidden } }` |
| `GET /search` | `q` (1–100 chars), `limit` ≤ 25, `offset` ≤ 200 | `{ items: (MovieSummary & { watched, onWatchlist, favourite: boolean })[], hasMore }`, FTS prefix match, ordered by bm25 then votes. Escape user input for FTS (quote each token) |
| `GET /movie/:tconst` | none | `MovieDetail` (404 `movies.notFound`) |
| `GET /recommendations` | `genre?`, `limit?` ≤ 50, `offset?` ≤ 200, `listId?` | `{ coldStart: boolean, top: Recommendation\|null, items: Recommendation[], genres: string[] /* the user's top 4 genres for the filter */, hasMore: boolean, listId: string }`. One ranked, diversified list of up to 200 items (+ the hero) is computed per (user, genre, library version) and sliced; `offset` counts items after the hero, and the hero is only on the first page. Pass the first page's `listId` to keep paging the same list after a library change (the last 8 lists per user are kept) |
| `GET /onboarding` | `limit?` ≤ 30 | `MovieSummary[]`: popular movies (≥ 50k votes, by votes) the user hasn't watched or dismissed, spread over decades |
| `GET /watchlist` | `sort` ∈ `WATCHLIST_SORTS` | `{ items: (MovieSummary & { addedAt, match: number\|null })[], totalRuntime }` |
| `GET /watched` | `limit?`, `offset?` | `{ items: (MovieSummary & { rating, lastWatchedOn, watchCount })[], total }`, newest watch first, undated last |
| `GET /stats` | `period` ∈ `STATS_PERIODS` | `{ total, thisYear, hours, averageRating: number\|null, byGenre: { genre, count }[] /* top 5 */ }` |
| `GET /hidden` | none | `MovieSummary[]` (dismissed) |
| `PUT /movie/:tconst/entry` | `{ rating?: 1–5\|null, onWatchlist?: boolean }` | `MovieEntryState` |
| `POST /movie/:tconst/watches` | `{ watchedOn: 'YYYY-MM-DD'\|null, note?: string\|null, rating?: 1–5\|null, favourite?: boolean }` | `MovieEntryState`; `favourite` sets or clears `favourite_at` in the same transaction, after the watch is added |
| `PATCH /watches/:id` | `{ watchedOn?, note? }` | `MovieEntryState` |
| `DELETE /watches/:id` | none | `MovieEntryState \| null` |
| `PUT /movie/:tconst/dismiss` | none | `MovieEntryState` |
| `DELETE /movie/:tconst/dismiss` | none | `MovieEntryState \| null` |

**Error keys:** `movies.notFound`, `movies.watchNotFound`, `movies.invalidRating`, `movies.invalidDate`, `movies.noteTooLong`, `movies.cannotDismissWatched`, `movies.catalogMissing`.

**Rejected dates:** future dates, and dates before 1888.

## 5. Recommender (`backend/src/modules/movies/movies-recommend.ts` + pure `movies-scoring.ts`)

**Signals (one weight per movie the user has an entry for):**
- **Rated:** `w = clamp((rating − 3) / 2, −1, 1)`, centred on the scale midpoint (centring on the user's mean made 4★ ratings negative).
- **Favourite:** `w = max(w, 1) + 0.25`, the strongest positive signal.
- **Watched, unrated:** `w = +0.3`.
- **Rewatches:** `+0.15` each, capped at `+0.45`.
- **Dismissed:** `w = −0.3`.
- **Watchlist only:** `w = +0.15` (a weak "interested" signal).

**Features:** `director:nconst`, `writer:nconst`, `actor:nconst` (weighted by billing: `1 / (1 + 0.25·(ordering−1))`), `genre:Name`, `decade:1990`.

**Profile:** `P[f] = Σ w_m · weight[type] · idf(f)` (person weights live in `movies-scoring.ts`; see the tuning note below), with `idf(f) = ln(N / (1 + df(f)))` over the recommendable catalogue. Compute it in SQL and cache it per catalogue mtime.

**Candidates (SQL):**
- movies with `imdb_votes ≥ RECOMMEND_MIN_VOTES` that share one of the user's top 60 positive people features;
- plus the top 300 by Bayesian rating in the user's top 3 genres;
- minus watched, watchlisted and dismissed movies.

**Score:**
- `sim = Σ_f∈movie P[f] · typeWeight · billing / sqrt(featureCount)`.
- `score = sim + 0.25 · bayes`, where `bayes = (v·R + m·C) / (v + m)` with `m = 25000` and `C` = the catalogue mean, normalised to 0..1.
- Drop candidates with `sim ≤ 0`, unless the user is in cold start.

**Match percent:** a monotonic, bounded map of the score, `1 + 98·(1 − e^(−score/k))`. Calibrate `k` so the user's best candidate usually lands at 85–97. It is deterministic. Write unit tests for the monotonicity and the bounds.

**Diversity:** walk the sorted list and allow at most 2 movies per director in the top 30.

**Cold start:** while fewer than `COLD_START_MIN_SIGNALS` signals exist, return `coldStart: true`, with items ranked by Bayesian rating within any genres the user has signals for (or across all genres). Cold start uses the user's strongest signal genre and ranks by the number of matching genres, then Bayesian rating.

**Tuning after review:** lower director/writer weights (writers only `ordering ≤ 2`), no IDF for genres, a genre-affinity factor, quality term `(bayes − C)/(10 − C)` with real weight, at most 2 films per franchise, no documentaries unless liked, no films under 60 min, list strictly in score order.

**Helpers used by the other slices:** `matchFor(userId, tconst): MovieMatch | null` (for detail) and `matchMany(userId, tconsts): Map<tconst, number>` (watchlist sort/badges). Both reuse the cached profile.

**Performance target:** under 150 ms for a user with 500 entries on the full catalogue. Cache the profile per user, invalidated by a per-user library version that the library bumps on every mutation.

## 6. Frontend (`frontend/src/app/movies/`)

- **Tokens and primitives.** Tokens go in `movies.css` as `mov-*` utilities with the same values as finance (imported from `globals.css` like `finance.css`). Write a short `DESIGN.md` in the folder that points at the finance DESIGN.md for the shared language and lists the movie-specific additions. The module gets its own small primitives (`ui.tsx`, `sheet.tsx`, `segmented.tsx`, `use-press.ts`), adapted from finance's. Do not import from `app/finance`.
- **Routes:**
  - `/movies?tab=voor-jou|watchlist|gezien|favorieten` is one page: `page.tsx` does the server fetch, `client.tsx` holds the shell.
  - `/movies/movie/[tconst]` is the detail page. Its server fetch is wrapped in `notFoundOn404`.
- **Shell:**
  - Mobile: a floating pill bottom nav (Voor jou / Watchlist / Gezien / Favorieten, icon above label), as in the design.
  - Desktop (≥ 1024 px): a left sidebar with the four tabs and their counts, "Zoeken" and a "Film loggen" button, as in `Desktop.dc.html`.
  - Every screen header has a search button and the "+"; both open the **search sheet** (the "+" titled "Gezien loggen").
- **Voor jou:**
  - The hero card shows the top match: a count-up match %, title, meta, and Watchlist toggle + Details buttons.
  - Under it, a genre segmented filter (Alles + the user's top 4 genres) and the "Meer voor jou" list, which loads more on scroll (the filter resets the paging). Desktop shows a grid of image cards with a save button.
  - Cold start shows an onboarding card ("Beoordeel een paar films") that opens the **onboarding flow**: one movie at a time with the image, Gezien + rating (5 shapes) / Gezien zonder cijfer / Niet gezien / Niet interessant. It is fast and keyboard-friendly.
- **Detail:**
  - A banner image (the TMDB backdrop, or a generative fallback art: deterministic colour + shape from a hash of the tconst, in the design's style), back and "Niet interessant" buttons.
  - The year, the English title, and the original title under it when it differs.
  - Meta chips: every genre, then runtime / director / language / IMDb rating; a match ring, subscription streaming services (NL), "Verhaal" (the overview), and cast.
  - Sticky actions: Watchlist toggle and "Gezien".
  - If watched: the watch history, with edit/delete of each watch, and the rating.
- **Search sheet (one search UI, one log flow):**
  - Opened without a movie, it starts with search (debounced, using the FTS endpoint, more results on scroll). Each row shows the art, title, year/director and watched / watchlist badges; the title and art open the detail page.
  - Two 44 px actions per row: a Watchlist toggle (optimistic, disabled once watched) and "Gezien", which shows the log form in the same sheet with a way back to the results.
  - The log form follows the design:
    - Wanneer: Vandaag / Gisteren / Kies datum / Onbekend, starting on Onbekend.
    - Cijfer: 5 shapes plus a word ("Matig", "Oké", "Goed", "Heel goed", "Meesterwerk"), and the Favoriet toggle under it (applied on save).
    - A switch "Alleen als gezien markeren" that hides the rating.
    - Notitie (optional).
    - "Opslaan bij gezien" shows a short toast and goes back to the search results (query, pages and scroll kept, the row now marked watched); opened for a preselected movie, it closes the sheet. There is no success step.
- **Watchlist:**
  - A count and the total runtime "opgespaard".
  - Sort segmented: Toegevoegd / Match / Duur.
  - Rows show the art, title, meta and match %.
  - Swipe left removes, swipe right marks as watched (opens the Log sheet). There are also explicit buttons for these, for desktop and for accessibility.
- **Gezien:**
  - Total, "+N dit jaar", hours watched, average rating.
  - "Per genre" bars with a Jaar / Alles period.
  - A "Favorieten" poster row; "Alles" opens the Favorieten tab.
  - "Recent gezien" with day/month, rating dots or "Gezien · geen cijfer", and genre; it loads more on scroll.
  - A link to "Verborgen" (the hidden list, with undo).
- **Favorieten:** every favourite (art, title, meta, rating, link to the detail page, unfavourite action), with an empty state.
- **Supporting files:**
  - `lib/api/movies.ts` is the client.
  - `lib/movies-lang.ts` holds the Dutch strings, spread into `lib/lang.ts`.
  - Pure helpers (art hash, rating words, date options) get unit tests next to their code.
- **Quality rules:** every tap target is ≥ 44 px, reduced motion is respected, there is no inline `style` except for dynamic values, and the layout is checked at 390 px and 1440 px widths.

## 7. Registration

- `DEFAULT_MODULES` gets `{ name: "movies", alias: "Filmavond", description: "Bijhouden welke films je zag, watchlist en aanbevelingen" }`.
- The frontend module entry in `frontend/src/lib/modules.ts` (title, colour, route, nav), plus `context.ts` and the `index.ts` mount.
- `backend/package.json` scripts: `movies:import`, `movies:media`.
- Root `AGENTS.md` gets a Movies bullet under "Modules & Domains". Both modules get their own `AGENTS.md` (backend + frontend) describing the files.
- Document the env vars in the backend module's AGENTS.md. The deploy is unchanged: on the server, run `movies:import` once by hand, then from a weekly systemd timer (documented, not automated by us).

## 8. Tests

- **Backend:**
  - Shared-rule tests.
  - Import parser tests, on tiny `.tsv.gz` fixtures generated in a temp dir during the test.
  - Catalogue fixture builder: `createTestCatalog(movies)` in `backend/src/modules/movies/test-catalog.ts` writes a temp catalogue, and `test-setup.ts` points `MOVIES_CATALOG_PATH` at the fixture dir.
  - Library rules, recommender unit tests (weights, IDF, diversity cap, cold start, match bounds), and route tests via `test-http.ts`, including cross-user isolation and the error keys.
- **Frontend:** helpers only.
- **Constraints:** no network, and never touch `sbase.db`.

## 9. Build plan

- **Foundation (one agent, first).** Everything shared, so the slices touch disjoint files:
  - the schema + migration, shared rules, the types + full route declarations with `t` schemas;
  - the module skeleton (`index.ts` composing `catalog`, `media`, `library`, `recommend`, with stubbed methods throwing `AppError(501, "common.notImplemented")`);
  - the catalogue schema/connection + test fixture builder, registration, env/gitignore, the frontend shell (tokens, primitives, nav, tabs, art fallback, placeholder screens), the full API client, lang file sections, and stub components with final props: `LogSheet`, `MatchRing`, `formatReasons`, `MovieArt`;
  - AGENTS.md files.

  After this, the contract is frozen; a change goes through the orchestrator.
- **Slice A: Catalogue & media** (backend import, search, detail, TMDB; frontend detail page + search step of the Log sheet).
- **Slice B: Library** (entries, watches, dismiss, hidden, watchlist, watched, stats; frontend Log sheet step 2, Watchlist, Gezien, Verborgen).
- **Slice C: Recommendations** (scoring, profile, candidates, reasons, cold start, onboarding, `matchFor`/`matchMany`; frontend Voor jou, desktop grid, onboarding flow, `formatReasons`, `MatchRing`).

Slices A–C run in parallel on the same checkout. Then three independent read-only reviewers check backend correctness/security, recommender quality, and frontend vs. design/conventions while the user tries the module.

## 10. Favourites (added after the first review)

- A watched movie can be marked as a favourite (`movie_entries.favourite_at`, migration `0059_movies_favourites.sql`). Favouriting an unwatched movie is `ValidationError("movies.cannotFavouriteUnwatched")`; deleting the last watch clears it.
- `PUT`/`DELETE /movie/:tconst/favourite`, `GET /favourites` (newest first). `MovieEntryState.favourite`, `counts.favourites`, `favourite` on watched items.
- UI: heart toggle on the detail page (watched only) and in the log form, a "Favorieten" row on Gezien whose "Alles" opens the Favorieten tab, a heart marker in "Recent gezien".
- Favourites are the strongest recommender signal (§5).

