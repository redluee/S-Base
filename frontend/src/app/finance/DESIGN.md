---
name: S-Base Finance
description: Personal finance module (overview, activity, subscriptions, accounts, settings)
colors:
  bg: "#0E1211"
  surface: "#161C1B"
  raised: "#1F2725"
  sheet: "#141A19"
  inset: "#1B2221"
  line: "#2C3634"
  fg: "#E6EBEA"
  strong: "#F1F5F4"
  soft: "#C9D1CF"
  subtle: "#A3ADAA"
  muted: "#8A9491"
  seg: "#B4BEBB"
  label: "#9FB0AB"
  out: "#9AA6A3"
  accent: "#00E3A4"
  accent-ink: "#04231A"
  accent-deep: "#00B884"
  budget: "#10231E"
  budget-track: "#1C3630"
  budget-label: "#8FA9A1"
  budget-note: "#A3BAB3"
  danger: "#FF8A7A"
  danger-bg: "#2A1C1A"
  danger-raised: "#3A2826"
  danger-fg: "#F2D4CF"
  danger-ink: "#2A0C07"
  hairline: rgba(230, 235, 234, 0.08)
  grid: rgba(230, 235, 234, 0.07)
  divider: rgba(230, 235, 234, 0.06)
  dash: rgba(230, 235, 234, 0.16)
  cursor: rgba(230, 235, 234, 0.35)
  backdrop: rgba(4, 7, 6, 0.72)
  glass: rgba(22, 28, 27, 0.92)
  tooltip: rgba(20, 26, 25, 0.94)
  account-colours: ["#00E3A4", "#A8EB3C", "#FFD84A", "#FF9A3D", "#FF5FB0", "#A07CFF", "#4D9DFF", "#2ED3F0"]
typography:
  hero:
    fontFamily: "'space-grotesk', sans-serif"
    fontSize: clamp(60px, 8vw, 112px)
    fontWeight: 700
    lineHeight: 0.95
    letterSpacing: -0.045em
  total:
    fontFamily: "'space-grotesk', sans-serif"
    fontSize: 52px
    fontWeight: 700
    lineHeight: 1
    letterSpacing: -0.04em
  title:
    fontFamily: "'space-grotesk', sans-serif"
    fontSize: 34px
    fontWeight: 700
    lineHeight: 1.05
    letterSpacing: -0.03em
  figure: { fontFamily: "'space-grotesk'", fontSize: 30px, fontWeight: 700, lineHeight: 1.1, letterSpacing: -0.02em }
  amount: { fontFamily: "'space-grotesk'", fontSize: 24px, fontWeight: 700, lineHeight: 1.1, letterSpacing: -0.02em }
  stat: { fontFamily: "'space-grotesk'", fontSize: 20px, fontWeight: 700 }
  step: { fontFamily: "'space-grotesk'", fontSize: 18px, fontWeight: 700 }
  body: { fontFamily: "'inter', system-ui, sans-serif", fontSize: 15px, fontWeight: 400, lineHeight: 1.5 }
  meta: { fontFamily: "'inter'", fontSize: 13px, fontWeight: 500 }
  eyebrow: { fontFamily: "'inter'", fontSize: 13px, fontWeight: 600, letterSpacing: 0.08em, textTransform: uppercase }
  eyebrow-sm: { fontFamily: "'inter'", fontSize: 12px, fontWeight: 600, letterSpacing: 0.08em, textTransform: uppercase }
  nav: { fontFamily: "'inter'", fontSize: 11px, fontWeight: 600 }
rounded:
  check: 7px
  field: 14px
  tile: 16px
  group: 20px
  card: 24px
  sheet: 28px
  full: 9999px
spacing:
  page-x: clamp(20px, 4vw, 56px)
  page-bottom: 128px
  section: 28px
  stack: 20px
  grid: 12px
  tight: 8px
motion:
  press: cubic-bezier(0.34, 1.8, 0.64, 1) 450ms, scale 0.94
  slide: cubic-bezier(0.34, 1.45, 0.64, 1) 560ms
  pop: cubic-bezier(0.34, 1.6, 0.64, 1) 420-520ms
  bounce: cubic-bezier(0.34, 1.3, 0.64, 1) 520-820ms
  exit: cubic-bezier(0.5, 0, 0.75, 0) 300ms
components:
  segmented: { backgroundColor: "{colors.surface}", thumb: "{colors.accent}", rounded: "{rounded.full}", padding: 4px, height: 44px }
  round-button: { backgroundColor: "{colors.surface}", size: 48px, rounded: "{rounded.full}" }
  pill-primary: { backgroundColor: "{colors.accent}", textColor: "{colors.accent-ink}", height: 48px, rounded: "{rounded.full}" }
  pill-secondary: { backgroundColor: "{colors.raised}", textColor: "{colors.fg}", height: 48px, rounded: "{rounded.full}" }
  input: { backgroundColor: "{colors.raised}", height: 48px, rounded: "{rounded.field}" }
  card: { backgroundColor: "{colors.surface}", rounded: "{rounded.card}", padding: 16-20px }
  sheet: { backgroundColor: "{colors.sheet}", rounded: "{rounded.sheet} {rounded.sheet} 0 0", maxWidth: 560px }
---

# Design System: Finance

The finance module has its own look, derived from the user's Claude Design prototype. Everything outside `/finance` keeps the root `DESIGN.md` ("The Signal Panel").

Tokens live in `finance.css` (imported once from `app/globals.css`) as Tailwind v4 theme values, so they are plain utilities: `bg-fin-surface`, `text-fin-muted`, `text-fin-hero`, `rounded-fin-card`, `ease-fin-press`, `shadow-fin-nav`. Never write hex literals in finance components. Account colours are data (stored per account) and are painted with the `text-fin-acct-*` utilities via `accountColorClass` (`account-icon.tsx`), never inline styles.

## 1. Overview

**North star: "The Pocket Ledger".** A calm, tactile money app you open with one thumb. Big numbers, soft dark-green surfaces, rounded everything, and springy, physical feedback. Each screen answers one question (How much do I have? Where did it go? What renews? Which account? How is it set up?) with one dominant figure.

Characteristics:
- Green-black canvas (`fin-bg`) with two tonal surface steps (`fin-surface`, `fin-raised`). No borders on cards; tone does the layering.
- Huge Space Grotesk numbers with tabular figures; Inter for all words.
- The accent (signal green as standard) for the active state of controls, the chart line and the one primary action per view; green (`fin-income`) for positive amounts.
- Pill and round shapes; no square corners anywhere.
- Motion is part of the meaning: thumbs slide, labels swipe in the direction you stepped, sheets bounce up, buttons squash when pressed.

## 2. Colours

- **Canvas** `fin-bg` #0E1211: page background, also the input well inside cards (budget input).
- **Surface** `fin-surface` #161C1B: cards, list rows, segmented track, stepper buttons.
- **Raised** `fin-raised` #1F2725: controls on a surface (inputs, secondary pills, icon chips, neutral thumb).
- **Sheet** `fin-sheet` #141A19 and **inset** `fin-inset` #1B2221 (rows nested in an expanded card or the import preview).
- **Line** `fin-line` #2C3634: sheet handle, dashed drop zone, empty-state glyph.
- **Text**: `fin-strong` #F1F5F4 for big figures and titles, `fin-fg` #E6EBEA for body, `fin-soft` #C9D1CF for secondary copy in panels, `fin-subtle` #A3ADAA for axis labels and inactive nav, `fin-muted` #8A9491 for eyebrows, meta and captions.
- **Accent** `fin-accent` #00E3A4 with ink `fin-accent-ink` #04231A on top of it; `fin-accent-deep` #00B884 for the toast dot.
- **Budget** card family: `fin-budget` #10231E background, `fin-budget-track` #1C3630, `fin-budget-label` #8FA9A1, `fin-budget-note` #A3BAB3. Also used for the subscriptions hero.
- **Outgoing** `fin-out` #9AA6A3: the muted counterpart of green in breakdown bars and the outgoing card decoration.
- **Transfer** `fin-transfer` #D9CBB0 (sand): the internal-transfer diamond in the activity list, so own transfers read apart from income (green) and spending (`fin-out`).
- **Muted ring** `fin-ring` #4A5552: the inactive subscription ring and the unchecked selection box in subscription rows.
- **Danger** (coral, never red): `fin-danger` #FF8A7A text/outline, `fin-danger-bg` #2A1C1A confirm panels, `fin-danger-raised` #3A2826 cancel inside them, `fin-danger-fg` #F2D4CF text on them, `fin-danger-ink` #2A0C07 on a solid coral button.
- **Hairlines** (white at low alpha): `fin-grid` chart gridlines, `fin-hairline` tooltip border and separators, `fin-divider` expanded-panel top border, `fin-dash` chart baseline, `fin-cursor` scrub line.
- **Overlays**: `fin-backdrop` behind sheets, `fin-glass` nav background (with 14px blur), `fin-tooltip` chart tooltip.
- **Account colours** `fin-acct-*` (`--color-fin-acct-green` … `-cyan`, used as `text-fin-acct-*` + `currentColor`): green #00E3A4, lime #A8EB3C, yellow #FFD84A, orange #FF9A3D, pink #FF5FB0, violet #A07CFF, blue #4D9DFF, cyan #2ED3F0. All as bright as the accent; no red (reserved for deleting). In the light theme each is darkened so it reads on a card.
- **Themes and accent**: the hex values here are the dark theme with the standard accent; the light values are in `app/theme.css`. `fin-accent*` and `fin-budget*` follow the accent the user picked for the module. Money that comes in is `fin-income` / `fin-income-deep`, which stays green.

## 3. Typography

Two families: **Space Grotesk** (`font-fin-display`, display and every number) and **Inter** (`font-fin-sans`, all words; self-hosted at `/fonts/inter.woff2`). The finance layout sets Inter as the base font.

| Token | Use |
|---|---|
| `text-fin-hero` | Overview total balance |
| `text-fin-total` | Subscriptions monthly total, Accounts total, breakdown sheet total |
| `text-fin-title` | Screen heading (h2), one per screen |
| `text-fin-figure` | Account balance, budget amount, empty-state title |
| `text-fin-amount` | Incoming/outgoing card amounts, sheet titles |
| `text-fin-stat` | Chart tooltip value |
| `text-fin-stat-fit` (15–20px) | Activity stat tiles (count, In, Uit); exact cents, wrap instead of truncating |
| `text-fin-step` | Stepper label, "all time" label |
| `text-fin-body` (15px) / `text-sm` (14) / `text-fin-meta` (13) / `text-xs` (12) / `text-fin-nav` (11, down to 9.5 below 380px) | Inter copy sizes |
| `fin-eyebrow` / `fin-eyebrow-sm` | Uppercase 0.08em labels above figures and fields (add a colour, usually `text-fin-muted`) |
| `fin-num` | Space Grotesk 700 + tabular figures; put on every amount |

Unlike the root system, Space Grotesk appears many times per screen: it is the voice of numbers, not a heading font.

Every amount shows exact cents (`€ 1.234,56`, true minus `−`), formatted only through `lib/finance-format.ts`; nothing is rounded to whole euros except chart axis tick labels (`€12,4k`). Long figures shrink (`text-fin-stat-fit`, `fitFigureSize`) or wrap; they never truncate.

## 4. Elevation

Flat tonal layers. Shadows only on things that float above the page: `shadow-fin-float` (toast, floating merge button), `shadow-fin-nav` (bottom nav, includes a 1px inner hairline). The header dot uses `shadow-fin-halo`. Highlights in charts use soft accent halos (`0 0 0 7-8px` accent at 18-20%).

## 5. Components

All primitives live in this folder; reuse them instead of rebuilding.

- **Pill button** (`Action` in `ui.tsx`): 48px tall, full radius. `default`/`primary` green with ink, `outline`/`secondary` raised, `ghost`, `destructive` (1.5px coral outline, transparent), `danger` (solid coral). Sizes `sm` 44px, `lg` 52px (sheet submit), `icon` 44px.
- **Round button** (`RoundButton`): 44/48/52px circle, `surface` or `raised` tone; stepper arrows, sheet close, budget minus/plus.
- **Press feedback**: every tappable control scales to 0.94 while held and springs back (`usePress` + `fin-press`).
- **Segmented control** (`Segmented`): surface track, 4px padding, sliding thumb (560ms `ease-fin-slide`). Accent tone (green thumb, ink label, inactive `fin-seg`) for period modes; neutral tone (raised thumb, `fin-strong` label, inactive `fin-subtle`) for filters. Buttons 44px tall.
- **Period selector** (`PeriodSelector`): segmented Maand/Jaar/Alles/Eigen, then a stepper (two round buttons around a swiping label), a centred "jan 2023 – vandaag" label, or two day inputs (Van / Tot en met; at least 7 days, not after today, inline Dutch error with a faint coral ring; no presets). The sub-row rises in on mode change.
- **Stat cards**: incoming/outgoing are `fin-surface` 24px-radius buttons with a large translucent decorative shape bleeding off a corner (circle 16% accent / square 13% out), an eyebrow in `fin-label`, a 32px raised arrow chip, and a `text-fin-amount` figure. Small stats (Activity count/In/Uit) are 20px-radius `fin-surface` tiles with `text-fin-stat-fit` figures in exact cents that wrap, never truncate or round.
- **Budget card**: `fin-budget` card, 24px radius, triangle decoration at 14% accent, figure, 12px pill progress bar on `fin-budget-track`, note row in `fin-budget-note`.
- **Scrub chart**: area chart, accent line 3px non-scaling with a top-down gradient fill (50% to 0), dashed start baseline, end dot with halo, y-axis labels in a 60px gutter in `fin-subtle`. Dragging or arrow keys (role="slider") shows a cursor line, a knob, and a floating `fin-tooltip` card with the date, balance and up to three transactions.
- **List rows**: groups of `fin-surface` rows separated by 2px gaps inside a 20px-radius clipped list; 14px/16px padding, 16px shape icon, label + meta, amount in `fin-num`. Group headers are 13px bold uppercase `fin-subtle` with a muted sum.
- **Bottom nav** (`BottomNav`): fixed, 16px from the bottom (plus safe area), max 480px, glass pill with 6px padding, five equal 54px buttons (20px stroke icon + 11px label, 9.5px on the narrowest phones; 8px side margin below 360px), sliding green indicator exactly one cell wide with an 18px radius so the labels stay inside it.
- **Sheet** (`Sheet`): bottom sheet on every width (max 560px, centred), `fin-sheet`, 28px top radius, handle, header with a 28px shape icon, title, caption and a round close. Slides up with a bounce (640ms), leaves in 300ms. Backdrop fades. Focus trap, Escape, scroll lock.
- **Toast** (`useToast` + `Toast`): light pill (`fin-fg` on `fin-bg` text) with a deep-green dot, 96px above the bottom, pops in, hides after 2.4s. `role="status"`.
- **Notice row** (`NoticeRow` in `overview-notice.tsx`): one compact 13px line with a 6px leading dot, `fin-muted` + `fin-ring` dot for info, `fin-soft` dot and text (role=status) for warnings; context such as incomplete data, history or scope under the Overview figures.
- **Inputs** (`inputClass`, `Select`/`selectVariant`, `Field`): 48px, `fin-raised` (`fin-surface` on the page canvas), 14px radius (16px for the period date inputs), 15px semibold; labels are `fin-eyebrow-sm` stacked 6px above.
- **Danger zone & hold button**: a collapsible surface card; destructive outline pill opens a sheet; type DELETE, then press and hold a 56px `fin-danger-bg` pill for 2 seconds while a coral fill sweeps across (mark the fill `data-fin-motion-keep` so reduced motion keeps it meaningful).
- **Empty state**: centred 88px thin ring in `fin-line`, `text-fin-figure` title, 15px `fin-subtle` copy, one raised pill.

## 6. Motion

- Press: `scale .94`, 450ms `ease-fin-press`.
- Thumbs and nav indicator: 560ms `ease-fin-slide`.
- Screen change: `animate-fin-screen` (slide 44px from the side you came from via `--fin-dir`, fade, 520ms).
- Stepper label: `animate-fin-swipe` (56px in the step direction, 820ms). Mode sub-row: `animate-fin-rise`. List rows: `animate-fin-row`, stagger 28ms up to 14 rows.
- Numbers and the chart tween over ~820ms (back-out for shapes, cubic-out for figures).
- `prefers-reduced-motion`: everything inside `[data-fin]` (layout and portals) drops to 1ms animations/transitions and press scaling is disabled; JS tweens must check `useReducedMotion()` and jump to the end value.

## 7. Do's and don'ts

Do:
- Use the fin-* tokens and primitives; join classes with `cx()`, not `cn()` (tailwind-merge mistakes `text-fin-hero` for a colour).
- Keep one dominant figure per screen and keep amounts in `fin-num`.
- Keep every tap target at least 44×44px, including segment buttons and colour swatches.
- Use coral only for destructive actions and errors.
- Portal anything `position: fixed` (sheets, toasts, floating buttons): the screen wrapper animates `translate`, which would trap fixed children.

Don't:
- Don't use hex literals, borders on cards, or nested cards (an expanded panel inside a card uses `fin-inset` rows, not another card).
- Don't use red, gradients on text, or side-stripe borders.
- Don't add shadows to resting surfaces.

## 8. How this differs from the root "Signal Panel"

| Root | Finance |
|---|---|
| Pitch black #000 canvas | Green-black #0E1211 canvas |
| Epilogue body | Inter body |
| Space Grotesk once per page | Space Grotesk for every number |
| Thin 10% white borders on cards | No borders; tonal layers only |
| 8-14px radii | 14-28px radii and full pills |
| Glow shadows for interaction | Springy scale and sliding thumbs for interaction |
| Restrained, mostly static | Motion carries state (direction, progress, confirmation) |
| Glassmorphism forbidden | One exception: the floating bottom nav (blurred glass) |

Shared with root: the same standard accent (#00E3A4, per module the user's own choice), dark and light theme, Dutch UI via `t()`, 44px tap targets, reduced-motion support.
