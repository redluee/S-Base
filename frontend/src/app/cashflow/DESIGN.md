# Design system: Cashflow

Cashflow looks like finance: read `../finance/DESIGN.md` first. It uses the same `fin-*` tokens; there is no copy of them. This file holds what cashflow adds: how a screen full of records, forms and settings stays calm.

**Start from a phone of 390 px.** A desktop shows the same column (at most 720 px) with more air, not more information.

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
| Texts in a row | 4: name, one short line, amount, one word |
| Lines in a row | 2, cut off, never wrapped, so all rows are equally high (about 70 px) |
| Things to press in a row | 1: the row itself |
| First row of a list | above 330 px; above 375 px while there is both an `Attention` line and a filter that is set |
| Filled green | the one main action, and the place in the navigation |
| Coloured text | only what needs attention (`fin-danger`) |
| Big figures | 1 per screen |
| Boxes in a box | 0 |

A row cuts off long texts with `ONE_LINE` (`styles.ts`); what opens shows them in full. When the text of the browser is set very large the rows wrap instead, and the sizes in `cashflow.css` grow with it. Write breakpoints in `rem`, so they do too.

## 3. Parts

All in this folder. Use them instead of building one like it; a change to one of them changes every screen.

| Part | For |
|---|---|
| `PageHeader`, `AddButton` (`page-header.tsx`) | Title of 34 px and, on the same line, the one main action. On a phone that is a round plus. At most one `AddButton` or two round buttons |
| `NoMatch` (`empty-state.tsx`) | A list in which nothing was found. With only a search word it does not speak of filters |
| `catchFocus` (`catch-focus.ts`) | Where the focus goes when what had it is gone. One frame is not enough for that in the production build |
| `ListToolbar`, `ChoiceChips` (`list-toolbar.tsx`) | Search and one round button that opens "Filteren en sorteren". Every filter and the sort order are in that sheet; what is set shows as a chip that a press removes. A list of fewer than 8 gets no search field |
| `RowGroup`, `ListRow` (`list-row.tsx`) | Rows. What rows share (month, sum) is in the head of the group, not in each row |
| `Attention` (`attention.tsx`) | One line above everything else for what has to be dealt with, leading to where that is done. At most one per screen |
| `RecordWindow`, `ActionList`, `EditButton` (`record-window.tsx`) | What a row opens when the record has no page of its own: facts, actions, "Bewerken" |
| `Facts` (`facts.tsx`) | Label and value, one per line. What is empty is left out, unless it is missing: then it says so in `fin-danger` |
| `Disclosure` (`disclosure.tsx`), in a `GROUP` | Settings that are rarely changed: folded, with their value in view. Opens by itself when a `Field` in it has an error |
| `FormWindow`, `InfoWindow` (`form-window.tsx`) | Sheets from the bottom edge, at most 560 px wide, buttons always in view. `wide` for a document |
| `Field`, `TextInput`, `SelectInput`, `AmountInput`, … (`field.tsx`) | Fields of 48 px. The label is a sentence (13 px), not capitals: forms here are longer than in finance |
| `RowMenu` (`row-menu.tsx`) | What is done now and then **on the page** of one record. Never in the rows of a list |
| `CashflowNav` (`nav.tsx`) | The floating pill. Overview, invoices, expenses and clients on a phone, the other two behind "Meer". Not on the invoice form |

`styles.ts` holds the classes that are used more than once (`PAGE`, `CARD`, `GROUP`, `ROW`, the buttons). `cn()` knows the text sizes and corners of finance, so it can be used here.

`cashflow.css` gives the variables of the shared controls (`components/ui`) the values of finance, inside `[data-cashflow]` and in every window, menu and question that opens from it. That is why `Button`, `Input` and `useConfirm()` need no classes of their own here.

## 4. Words and figures

- Amounts always in full (`€ 1.234,56`) with `fin-num`, through `cashflow-format.ts`.
- One short line means one: two facts at most, with ` · ` between them. The btw of an invoice line may be a third, and is only named when it is not the usual 21%.
- No explanation next to a field that explains itself. A hint only where people go wrong without it.
- A total next to a heading is the plain sum of the rows under it. Drafts are not sent yet, so sorted by date they have a group of their own above the months (`invoiceGroups`).
- Status words: Concept, Openstaand, Betaald in `fin-muted`; "17 dagen te laat" in `fin-danger`. No icon next to them.
- A section title is `SECTION_TITLE` (small capitals). There is one `h1` per page.

## 5. Forms

- First what is filled in almost every time, in the order in which people think of it. Then a `GROUP` of `Disclosure`s.
- A folded section says what is filled in ("2026-022 · 20 dec 2026"), so opening it is only needed to change it.
- Fields in a folded section stay mounted. Text that is no number would otherwise be saved as empty without a word.
- An error opens the section it is in, and gets the focus (`focusFirstInvalid`).
- Lines of an invoice are rows too: folded they show what, how much and the total; one is open at a time.

## 6. Motion

As in finance: buttons give way when pressed, the pill slides, sheets rise. The outer element has `data-fin`, which switches motion off for who asks for that.
