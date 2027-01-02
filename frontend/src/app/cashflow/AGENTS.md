# Frontend Cashflow Module Guide

Design: `DESIGN.md` in this folder. It takes over the look of finance (`fin-*` tokens) and sets limits that keep the screens calm. It replaces the root `DESIGN.md` for this module.

## Route Map (`frontend/src/app/cashflow/`)
| Path | Client | Responsibility |
|------|--------|----------------|
| `/cashflow` | `client.tsx`, `overview/` | The figures and the month chart of one year (`?year=`), what still has to come in, the KOR and the best clients |
| `/cashflow/invoices` | `invoices/client.tsx` | Invoices per month, search, and one sheet for filters and sorting |
| `/cashflow/invoices/[id]` | `invoices/[id]/client.tsx` | One invoice: lines, payment details, client, what is still missing |
| `/cashflow/invoices/new` | `invoices/new/client.tsx` | New invoice, or edit one with `?edit=<id>` (state in `use-invoice-form.ts`) |
| `/cashflow/expenses` | `expenses/client.tsx` | Expenses per month with receipts and a total per category |
| `/cashflow/clients` | `clients/client.tsx` | Clients by relevance; the chosen one (`?client=<id>`) with its figures, next to the list or in a window on a phone |
| `/cashflow/projects` | `projects/client.tsx` | A list; a row opens the record, and from there its form |
| `/cashflow/trade-names` | `trade-names/client.tsx`, `business/` | "Mijn bedrijf": whether the business uses the KOR (`#kor`), and its trade names |

`?new=1` opens the "new" window on expenses, projects, clients and trade names, `?edit=<id>` the window of one record (`use-window-from-address.ts`).

## Building blocks
Use these before making something new, so every screen keeps the same edges, sizes and behaviour.

| File | What |
|------|------|
| `hues.ts`, `icon-tile.tsx` | Which colour and icon everything has, and how they are drawn |
| `stat-panel.tsx`, `animated-euro.tsx` | Figures that belong together in one card, and an amount that counts to its new value |
| `styles.ts` | Page width, groups, rows, buttons, focus rings. Buttons are 44px and fields 48px on every screen |
| `page-header.tsx`, `back-link.tsx`, `nav.tsx`, `empty-state.tsx` | Title with its action, the way back to a list with its filters and place (`way-back.ts`), module navigation, a page without records |
| `field.tsx`, `form-window.tsx`, `use-saving.ts` | A labelled field with its hint and error, a window with a form (asks before typed text is lost), one save at a time |
| `list-row.tsx`, `record-window.tsx`, `facts.tsx`, `use-records.tsx` | Rows of a list, what a row opens, and creating, editing and deleting records |
| `attention.tsx` | The one line that says what has to be dealt with |
| `disclosure.tsx` | Folded settings that show their value, and open by themselves when a field in them is wrong |
| `row-menu.tsx` | What is done now and then on the page of one record; not for rows |
| `list-toolbar.tsx`, `filter-select.tsx`, `use-url-filters.ts`, `search.ts` | Search and filters (pills, or a sheet on a phone), filters that stay in the address, and matching on words and amounts |
| `in-use-window.tsx` | Why a client or trade name that is on invoices can not be deleted |
| `invoices/vat-lines.tsx` | The total without btw and the btw per rate, below the lines of an invoice |
| `business/kor-card.tsx`, `business/kor-meter.ts`, `kor-text.ts` | The switch for the KOR of the business, its card on the overview, and what there is to say about the limit |
| `toast.tsx` | Says what was done, with an undo where one exists |
| `use-leave-guard.ts` | Asks before a changed invoice is left by a link, the back button or closing the tab. Leave after a save with its `done()` |
| `invoices/use-invoice-actions.tsx` | Everything that can be done with an invoice, on its own page and in the form: mail, PDF, paid, sent, delete |
| `invoices/invoice-pdf.tsx`, `invoices/preview-window.tsx` | The invoice as a PDF on screen |
| `invoices/missing-list.tsx`, `invoices/incomplete-window.tsx` | What is still missing on an invoice. Details of the client and the sender are filled in on the spot |
| `document-window.tsx`, `pdf-view.tsx` | Contracts, receipts and invoices on screen (`lib/pdfjs.ts`) |

## Rules
- Filled accent (green as standard) is only for the one main action of a page and for where you are. Other colours come from `hues.ts` and go on icons and marks, never on words; only what needs attention colours its text (`fin-danger`).
- Order of the clients: `byRelevance` in `backend/src/shared/cashflow-clients.ts`, from the number of invoices (40%), income (30%), last invoice (20%) and when it was added (10%). Their figures come from `cashflow-client-stats.ts`; do not add them up again here.
- A draft with a date counts as planned in the year of that date, also in a year to come. That is what the year switch of the overview goes up to.
- Before something is added to a screen: is it always needed, needed after opening, or already there? See `DESIGN.md`.
- Amounts are typed with a comma or a point through `parseAmount`; what cannot be read is an error at the field, never another number.
- Status, late and payment terms come from `backend/src/shared/cashflow.ts`; do not derive them again here.
- After a failed save the first wrong field gets the focus.
- Chart colours are checked for colour blindness on the dark card `#161c1b`. The chart works by touch, mouse and arrow keys and has a table view.
- `cashflow-pdf-builder.tsx` makes the PDF for both the preview and the mail.
- The backend keeps when an invoice and its last reminder were mailed (`mailedAt`, `remindedAt`). Which text a mail gets is in `invoices/email-text.ts`; whether it is a reminder is `isReminder` in the shared rules.
- One word for one thing: "Versturen" for sending, "uiterste betaaldatum" for the due date, "Openstaand" for sent and not paid.

## Btw and the KOR
- Every line has its own rate (`vatRate`: 21, 9, 0, or null for no btw at all), 21% to start with. With the KOR all rates are null. Prices of lines are always without btw.
- `vatGroups` in the shared rules calculates the btw: per rate over the sum of its lines, with a discount spread over the rates. The backend keeps the result in `vatTotal` on the invoice. Never add it up again elsewhere.
- `total` of an invoice is what has to be paid, so with btw; so is everything that is open. Turnover (year figures, month chart, the limit of the KOR) is without btw.
- Invoices from before btw was calculated have no rates and `vatTotal` 0. Some have a line "21% btw" of their own; their amounts must never change.
- The limit is € 20.000 per calendar year (`KOR_LIMIT`), over all invoices that were sent, by invoice date. From 80% the overview and the start page say so. The invoice that goes over it and the ones after it need btw: as long as one of them still has the KOR on, the notice stays, also in the next year (`cashflow-kor.ts`). In the form and on its page such an invoice is marked (`exceedsKor`).
- The business says once whether it uses the KOR (`cashflow_settings`, `PUT /api/cashflow/kor`); until then it follows the invoice that was made last. Every invoice keeps its own `isKor`: a new one starts with that of the business, what was sent never changes, and drafts only change when asked (`POST /api/cashflow/kor/drafts`).
- When the limit is passed the KOR ends by itself for the rest of the year (`isActive` is false while `usesKor` is still true): new invoices get btw and the card says that it is still on while the limit was passed.
- "Gepland" is the drafts with a date, in amount and in number (`plannedCount`). The overview of a year to come is about those: it leaves out the KOR and the figures that are still zero.

## Fixed checks
Do these after every change to a screen or window, next to `bun run test:all` and the build. The screens were once too full; that comes back one small addition at a time.

1. **Measure.** Open the screen at 390 x 844 with real-looking data (long names, something overdue, more than ten records) and run this in the console. The limits are in `DESIGN.md` section 2.

   ```js
   const rows = [...document.querySelectorAll("main ul > li")].filter((li) => li.offsetParent && li.querySelector("a, button"));
   console.table(rows.slice(0, 8).map((li) => ({ texts: li.innerText.split("\n").filter(Boolean).length, height: li.offsetHeight, presses: li.querySelectorAll("a, button").length, top: Math.round(li.getBoundingClientRect().top + scrollY) })));
   ```

2. **Look.** Compare it with the screen as it was, on a phone and on a desktop. For everything that was added: always in view, after opening, or gone?
3. **Nothing lost.** Every fact and action of the old screen is still there, or was already shown elsewhere on it. What is late, missing or wrong shows without a tap, and a folded field with an error opens by itself.
4. **Edges.** 320 px wide without scrolling sideways, browser text at 200%, keyboard only, an empty module, a save that fails.
5. **Let someone else judge.** Someone who did not build it (for an agent: a new agent that gets no explanation of the choices) judges the screen on calm and clarity, next to finance. Repeat until nothing important is found.
