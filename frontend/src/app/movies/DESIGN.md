# Movies design

The movies module ("Filmavond") uses the finance visual language. Read `frontend/src/app/finance/DESIGN.md` for the shared rules: colours, Inter + Space Grotesk, soft geometric shapes, springy press, the floating pill nav, sheets, segmented controls, reduced motion. The visual reference is the Claude Design export in `docs/movies-design/*.dc.html` (For You, Detail, Log, Watchlist, Watched, Desktop). Treat it as a picture: never copy its inline styles, and translate its copy to Dutch through `t()`.

## Tokens

`movies.css` declares the same values as `finance.css` under a `mov-*` prefix (`bg-mov-surface`, `text-mov-muted`, `rounded-mov-card`, `ease-mov-press`, `mov-press`, `mov-focus`, `mov-eyebrow-sm`, `mov-num`, `animate-mov-screen`, …). Never use hex literals in components and never import from `app/finance`. Reduced motion is scoped to `[data-mov]` (set in `layout.tsx`; portals add `data-mov=""` themselves, as `sheet.tsx` does).

## Movie-specific additions

| Token / pattern | Use |
|---|---|
| `mov-art-{blue,pink,amber,lime,violet}` + `-bg` | Generative fallback art: a dark canvas (`-bg`), a large disc at 40% opacity and one solid shape (circle, rotated square, triangle) in the ink colour. Picked by `art-seed.ts` from a hash of the tconst, so a movie always gets the same art. The art stays dark in the light theme (`data-theme="dark"` on `MovieArt`); the ink colours used on the page itself are darker there. |
| `mov-art-chip` | Translucent dark chip over art (the match % on desktop cards). |
| `mov-light` / `mov-light-ink` | The light "Film loggen" button in the sidebar. |
| Images | TMDB backdrop (fallback poster) through `MovieArt`, plain `<img>` hotlinked from `image.tmdb.org`, `object-cover`. Sizes: `w342` for rows and cards, `w780` for the hero, `w1280` for the detail banner. |
| Streaming | Detail page, "Te streamen op": subscription services only, as `bg-mov-surface` pills (32px `w92` logo + name, 44px high) that open the TMDB watch page in a new tab; a muted line when none; always the "Bron: JustWatch" credit (TMDB terms). Hidden when the lookup failed. |
| Match % | Space Grotesk tabular numbers in the accent; the hero counts up from 0 (skip the count-up under reduced motion). |
| Rating | Five shapes plus a word (Matig, Oké, Goed, Heel goed, Meesterwerk); never stars. |
| Nav | Mobile: floating pill (`bg-mov-raised`) with four items (Voor jou, Watchlist, Gezien, Favorieten), icon above an 11px label; active item on `bg-mov-bg` with accent text. Desktop ≥ 1024px: the sidebar card with the four tabs and their counts, "Zoeken" and the light "Film loggen" button. |
| Toast | Light pill (`bg-mov-light`) with an accent check, above the mobile nav, bottom of the screen on desktop; a `role="status"` live region. Used after logging a watch. |
| Infinite lists | A sentinel near the end loads the next page; a quiet "Meer films laden…" line while it loads, a visually hidden "Meer laden" button for keyboard and screen readers. |

## Layout

- Mobile first, checked at 390px and 1440px. Every tap target is at least 44×44px.
- Screen header: eyebrow, one h1 (Space Grotesk), on the right the round search button and the round "+" (search sheet titled "Gezien loggen"); the "+" is hidden from 1024px.
- Desktop: sidebar 248px + main column up to 1120px; "Meer voor jou" becomes a grid of image cards with a save button.
- No inline `style` except for dynamic values (tab slide direction, progress widths).
