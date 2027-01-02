# Design system: Cashflow

Cashflow looks like finance: read `../finance/DESIGN.md` first. It uses the same `fin-*` tokens; there is no copy of them. This file holds what cashflow adds: how a screen full of records, forms and settings stays calm without becoming flat.

**Start from a phone of 390 px.** A desktop is a layout of its own that uses its width: see "Desktop".

## 1. The rule behind every other rule

For each thing on a screen, choose one of three:

1. **Always in view**: what the user came for, and what needs attention.
2. **After opening**: everything else that is true or possible.
3. **Gone**: what is already said somewhere else on the same screen.

Nothing disappears from the module: what leaves a row is in the record that opens from it. Attention never hides: overdue invoices, missing details and errors show without a tap.

Adding something to a screen that is already full means it goes behind a tap, or something else does.

## 2. Limits

These are measured on a phone of 390 x 844 (see "Fixed checks" in `AGENTS.md`):

| What | Limit |
|---|---|
| Texts in a row | 4: name, one short line, amount, one word. On a desktop at most 3 columns more |
| Lines in a row | 2, cut off, never wrapped, so all rows are equally high (about 70 px) |
| Things to press in a row | 1: the row itself |
| First row of a list | above 330 px, or above 440 px below a card with figures; four whole rows are in view on the first screen |
| Filled with the accent | the one main action, and the place in the navigation |
| Large shapes (circles) in a background | 1 in the module: on the year card of the overview |
| Cards for figures | 1 per screen: figures that belong together share one `StatPanel` |
| Coloured text | only what needs attention (`fin-danger`) |
| Big figures | 1 per screen; the figures of a `StatPanel` are at most 24 px (`cf-fit`) |
| Boxes in a box | 0 |

A row cuts off long texts with `ONE_LINE` (`styles.ts`); what opens shows them in full. When the text of the browser is set very large the rows wrap instead, and the sizes in `cashflow.css` grow with it. Write breakpoints in `rem`, so they do too.

## 3. Parts

All in this folder. Use them instead of building one like it; a change to one of them changes every screen.

| Part | For |
|---|---|
| `PageHeader`, `AddButton` (`page-header.tsx`) | Icon and colour of the section, title of 34 px and, on the same line, the one main action. On a phone that is a round plus. At most one `AddButton` or two round buttons |
| `NoMatch` (`empty-state.tsx`) | A list in which nothing was found. With only a search word it does not speak of filters |
| `catchFocus` (`catch-focus.ts`) | Where the focus goes when what had it is gone. One frame is not enough for that in the production build |
| `StatPanel`, `Stat` (`stat-panel.tsx`) | Up to five figures in one card, each with a small icon in its colour. Never a card for each figure |
| `RowIcon` (`icon-tile.tsx`) | A bare icon in its own colour, in front of a row or a heading. No box: in a list boxes repeat on every line |
| `IconTile`, `ClientAvatar` (`icon-tile.tsx`) | An icon on a tint of its colour, only in the side menu, the title on a phone and the head of a window or the KOR card; the initials of a client also in rows |
| `ListToolbar` (`list-toolbar.tsx`) | Search and filters. On a phone the filters are behind one round button and what is set shows as a chip that a press removes; on a desktop each filter is a pill next to the search field. `sort` is for a list whose order matters most: always in view. A list of fewer than 8 gets no search field |
| `RowGroup`, `ListRow` (`list-row.tsx`) | Rows, with an icon or avatar in `lead` and, on a desktop, `wide.columns`. What rows share (month, sum) is in the head of the group, not in each row |
| `Attention` (`attention.tsx`) | One line above everything else for what has to be dealt with, leading to where that is done. At most one per screen |
| `RecordWindow`, `ActionList`, `EditButton` (`record-window.tsx`) | What a row opens when the record has no page of its own: facts, actions, "Bewerken" |
| `Facts` (`facts.tsx`) | Label and value, one per line. What is empty is left out, unless it is missing: then it says so in `fin-danger` |
| `Disclosure` (`disclosure.tsx`), in a `GROUP` | With an icon. Settings that are rarely changed: folded, with their value in view. Opens by itself when a `Field` in it has an error |
| `FormWindow`, `InfoWindow` (`form-window.tsx`) | Sheets from the bottom edge, in the middle on a desktop, at most 560 px wide, buttons always in view. `wide` for a document |
| `Field`, `TextInput`, `SelectInput`, `AmountInput`, … (`field.tsx`) | Fields of 48 px. The label is a sentence (13 px), not capitals: forms here are longer than in finance |
| `RowMenu` (`row-menu.tsx`) | What is done now and then **on the page** of one record. Never in the rows of a list |
| `CashflowNav`, `CashflowSidebar` (`nav.tsx`) | From 64 rem a list on the left with all six sections. Below that the floating pill. Overview, invoices, expenses and clients on a phone, the other two behind "Meer". Not on the invoice form |

`styles.ts` holds the classes that are used more than once (`PAGE`, `CARD`, `GROUP`, `ROW`, the buttons). `cn()` knows the text sizes and corners of finance, so it can be used here.

`cashflow.css` gives the variables of the shared controls (`components/ui`) the values of finance, inside `[data-cashflow]` and in every window, menu and question that opens from it. That is why `Button`, `Input` and `useConfirm()` need no classes of their own here.

## 4. Colour and icons

`hues.ts` is the only place that decides which colour and icon something has. A screen asks it for a `Look`.

- A colour always means the same thing. Income and paid are green, still open is yellow, planned (a draft) is cyan, expenses are violet, late or wrong is `fin-danger`.
- Each section has one too: overview lime, invoices green, expenses violet, clients pink, projects cyan, my business sand. Its page title and its place in the navigation wear it.
- A client keeps its colour wherever it is shown (`clientHue`). So does an expense category (`categoryLooks`); one made up by the user gets a colour that is still free.
- Orange and blue of finance are not used: next to the green they look like another module.
- Colour goes on icons, tiles, bars and marks. **Text stays in the text colours**; only `fin-danger` may colour a word.
- `TINT` is an icon on a tint of itself, `INK` only the icon, `SOLID` a bar or what is chosen. At most one tinted card per page: the band with its figures, in the colour of the section (`BAND`). No gradients, no coloured edges.
- Every icon stands next to a word, or has a name for who does not see it.
- The chart uses income `fin-income-deep` (green whatever the accent), open yellow, planned a dashed cyan outline, expenses violet. The order is checked for colour blindness on the dark card `#161c1b`.

## 5. Desktop

From 64 rem (`lg`) the menu stands on the left and rows get their columns. Two columns on a page (`COLUMNS`, `STICKY`, `useWideScreen`) start at 80 rem (`xl`): before that there is no room for them next to the menu. Same parts and words as on a phone, next to each other instead of below.

- At most 1440 px: the sections on the left (240 px), the page next to them. Both columns of a page start at the same height (`COLUMNS`).
- What belongs to a list is beside it and stays in view (`STICKY`): the chosen client next to the clients, the categories next to the expenses, the PDF next to an invoice, settings and total next to the lines of a new invoice.
- A row uses its width for one or two facts that a phone has behind a tap (number, date, when to pay). A bare date in a column is the date of the record; any other date says what it is ("uiterlijk 5 jan", "betaald 21 mei").
- Filters are in view as pills in one line.

## 6. Words and figures

- Amounts always in full (`€ 1.234,56`) with `fin-num`, through `cashflow-format.ts`.
- One short line means one: two facts at most, with ` · ` between them. The btw of an invoice line may be a third, and is only named when it is not the usual 21%.
- No explanation next to a field that explains itself. A hint only where people go wrong without it.
- A total next to a heading is the plain sum of the rows under it. Drafts are not sent yet, so sorted by date they have a group of their own above the months (`invoiceGroups`).
- Status words: Concept, Openstaand, Betaald in `fin-muted`; "17 dagen te laat" in `fin-danger`. The icon in front of the row has the colour of the status.
- `clientSort.relevance` is the usual order of the clients: see `AGENTS.md`.
- A section title is `SECTION_TITLE` (small capitals). There is one `h1` per page.

## 7. Forms

- First what is filled in almost every time, in the order in which people think of it. Then a `GROUP` of `Disclosure`s.
- A folded section says what is filled in ("2026-022 · 20 dec 2026"), so opening it is only needed to change it.
- Fields in a folded section stay mounted. Text that is no number would otherwise be saved as empty without a word.
- An error opens the section it is in, and gets the focus (`focusFirstInvalid`).
- Lines of an invoice are rows too: folded they show what, how much and the total; one is open at a time.

## 8. Motion

As in finance: buttons give way when pressed (`PRESS`), the pill slides, sheets rise. Cashflow adds, in `cashflow.css`:

- The parts of a page come in one after the other (`.cf-page`), and so do rows (`rowDelay`, at most twelve steps).
- Amounts count to their new value (`AnimatedEuro`), bars grow from their line (`animate-cf-grow`, `animate-cf-widen`), a chosen icon pops (`animate-cf-pop`).
- Clients slide to their new place when the order changes (`useListFlip`). The figures of a year come in from the side the year is on.
- Motion says what changed. Nothing moves by itself or keeps moving, and nothing has to be waited for: all of it is over within a second.
- The outer element has `data-fin`, which switches motion off for who asks for that, delays included.
