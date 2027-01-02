# S-Base for Android

Native app (Kotlin, Jetpack Compose) for the whole of S-Base. Separate from `android/` (Momenten, the photo backup).

| Path | What |
|---|---|
| `core/` | Session and Cloudflare Access (`net/`), offline data (`store/`), texts (`text/`), design kit (`ui/`), shell contracts (`app/`) |
| `feature/<module>/` | One module of the web app each: documents, reducers, screens, tests. Package `nl.sbase.<module>` |
| `app/` | Activity, navigation, login, sync overview, widgets, shortcuts |
| `testkit/` | Fake server, live backend, screenshots |

A feature module depends on `core` only. Its build file is `plugins { id("sbase.feature") }` plus extra dependencies. New folders
in `feature/` are picked up by themselves. A `class <Name>Feature : Feature` in the package root is listed in `app/…/App.kt`.

## Data: documents and changes

- **Document** (`store/Doc.kt`): the answer of a GET, kept on the phone. `doc<Snapshot>("/todo", "todo") { value, change -> … }`.
  Screens read it with `val state by rememberDoc(Docs.snapshot)` and show it with `Loaded(state, onRetry) { … }`.
- **Change** (`store/Change.kt`): everything the user does, as the request to send. `actions.submit(change)` saves it, and it shows at
  once because the reducer of each document runs over all unsent changes. Never wait for the network to update a screen.
- **Reducers** are pure, never throw, return the value unchanged for what they do not know, and are unit tested. They run again when the
  server accepted the change, with real ids filled in and `change.answer` set (the response; use it when it is the full row).
- **New rows** get `newId = Ids.next()`; later changes may use that id in the path or body, it is replaced when the real one is
  known. `idField` says where the answer has the id. Detail screens use `rememberDocById`. Build the detail of a new row in the reducer
  from `null`.
- **Files**: `rememberFilePicker { file -> … }` gives a `LocalFile` copy; submit `Change(file = file, …)` and use `file.url` in later
  changes. `SbImage(url)` shows local and server addresses.
- **Field edits**: PATCH only what changed, `body("name" to value)`; give typed fields a `merge` key so typing sends one request.
- **Undo** (delete, complete): `actions.submitWithUndo(change, text) { inverse }`.
- **Only live** (start a server, AI import, scan, mail): `actions.live { core.api.call<T>("POST", path, body) }` followed by
  `core.store.invalidate(module)`. Disable or explain offline; never fail silently.
- Rules (statuses, limits, calculations) live in `backend/src/shared/<module>.ts`. Port them once per module in a `Rules.kt`, name the source
  file, and port its tests.
- `Feature.prefetch()` lists the documents needed to use the module offline.
- Decode with `@Serializable` data classes that only hold what is used; give fields defaults so a newer server does not break the app.

## Screens

- Routes are the paths of the web app (`/recipes/{id}`), so links work in both. Use `LocalNavigate.current("/path")` and `LocalBack`.
- **The web app at phone width is the design.** Same sections, order, cards, tabs, words and motion as `frontend/src/app/<module>`. Only the
  top bar differs: `SbScreen(title)` shows the icon of the module, the title and the actions, without a back button (Android's back gesture
  does that). `onBack` is only for going back with a question, such as unsaved changes. What a phone adds (swipe, haptics, offline state,
  system pickers) stays, in the same style.
- Icons come from the Lucide library, except the ones in `core/ui/icons`: those look different in its older version. Compare a new icon
  with the web app.
- Use the kit in `core/ui`: `SbScreen`, `SbCard`, `SbButton`, `SbField`, `SbSheet`, `SbModal`, `rememberConfirm`, `SbMenu`, `SbChip`, `SwipeRow`,
  `PullRefresh`, `SearchField`, `DayField`, `Numbers`, `Dates`, `RollingNumber`, `SparkLine`, `Markdown`, `Haptics`. Lists are `LazyColumn` with
  stable `key`s, `contentType` and `Modifier.animateItem()`. Reordering: `sh.calvin.reorderable`.
- **Motion** (`Motion.kt`): the curves and times of the web app. Use `Modifier.enter(Entrance.Rise, delay)` for what comes in, `Motion.*` with
  `tween` for the rest, never a default `spring()`. A sheet that grows out of a button: `rememberOriginAnchor()`, `Modifier.anchor()` and
  `SbSheet(origin = …)`. Everything stands still, or only fades, with `Sb.reducedMotion`.
- **Tokens** (`Theme.kt`): `Sb.colors` and `Sb.type`, `Tw.*` for Tailwind colours, `FinColors.*` for what `finance.css` adds. 1 css px is 1dp or 1sp.
- **Themes and accents** (`Look.kt`, `Palettes.kt`): the user picks dark, light or the phone's own, and an accent per module. `Tw`, `FinColors`,
  `SignalPalette` and `FinPalette` answer with the theme that is on, so never keep a colour in a top-level `val`; write a `get()`. `Tw.white`
  is the ink of the page, `Color.White` is always white. Use `Sb.colors.accent` with `onAccent`, `positive` for success, `Look.badge(id)` and
  `module.color` for a module, `Accents.readable` for a stored colour as text and `Accents.inkOn` for what is on a fill. What stays dark, such
  as a viewer, goes in `SbTheme(SignalDark)` with `TwDark`. Run the screens with `-Plook=light -Paccent=#ff6b5e` as well.
- Design rules are those of `DESIGN.md` at the repo root; Finance, Cashflow and Filmavond wrap themselves in `SbTheme(FinPalette)`.
  Every screen works at 360dp wide, on a tablet, and with large text. Touch targets are at least 44dp, icons have names.
- All text through `t("key", "name" to value)`. The keys of the web app are there (`core/src/main/assets/lang/web.json`, generated by
  `bun run scripts/mobile-lang.ts`; never edit it). Texts that only exist here: `feature/<module>/src/main/assets/lang/<module>.json`.
- Icons are `com.composables.icons.lucide.Lucide.<Name>` (plus `MoreIcons`), the same names as on the web.
- Heavy work (sorting, grouping, parsing) is remembered or done off the main thread, never in a scroll path. Read animated values in
  `graphicsLayer`/`offset` lambdas.
- Code is English. Comments only say what the code cannot. Files stay under about 400 lines.

## Commands

```sh
./gradlew :feature:todo:testDebugUnitTest                                   # tests of one module
./gradlew :feature:todo:testDebugUnitTest -Proborazzi.test.record=true      # also writes build/screenshots
SBASE_TEST_URL=http://127.0.0.1:3001 ./gradlew …                            # also runs tests against a real backend (seed data)
./gradlew :app:assembleRelease                                              # app/build/outputs/apk/release
```

Never run tests against a backend with real data: use a copy with its own `DB_PATH`.
