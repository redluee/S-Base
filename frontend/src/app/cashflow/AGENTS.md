# Frontend Cashflow Module Guide

Design: `DESIGN.md` in this folder. It takes over the look of finance (`fin-*` tokens) and sets limits that keep the screens calm. It replaces the root `DESIGN.md` for this module.

## Route Map (`frontend/src/app/cashflow/`)
| Path | Client | Responsibility |
|------|--------|----------------|
| `/cashflow` | `client.tsx`, `overview/` | What still has to come in, then the figures and the month chart of one year (`?year=`) |
| `/cashflow/invoices` | `invoices/client.tsx` | Invoices per month, search, and one sheet for filters and sorting |
| `/cashflow/invoices/[id]` | `invoices/[id]/client.tsx` | One invoice: lines, payment details, client, what is still missing |
| `/cashflow/invoices/new` | `invoices/new/client.tsx` | New invoice, or edit one with `?edit=<id>` (state in `use-invoice-form.ts`) |
| `/cashflow/expenses` | `expenses/client.tsx` | Expenses per month with receipts and a total per category |
| `/cashflow/projects`, `/clients`, `/trade-names` | `*/client.tsx` | A list; a row opens the record, and from there its form |

`?new=1` opens the "new" window on expenses, projects, clients and trade names, `?edit=<id>` the window of one record (`use-window-from-address.ts`).

## Building blocks
Use these before making something new, so every screen keeps the same edges, sizes and behaviour.

| File | What |
|------|------|
| `styles.ts` | Page width, groups, rows, buttons, focus rings. Buttons are 44px and fields 48px on every screen |
| `page-header.tsx`, `back-link.tsx`, `nav.tsx`, `empty-state.tsx` | Title with its action, the way back to a list with its filters and place (`way-back.ts`), module navigation, a page without records |
| `field.tsx`, `form-window.tsx`, `use-saving.ts` | A labelled field with its hint and error, a window with a form (asks before typed text is lost), one save at a time |
| `list-row.tsx`, `record-window.tsx`, `facts.tsx`, `use-records.tsx` | Rows of a list, what a row opens, and creating, editing and deleting records |
| `attention.tsx` | The one line that says what has to be dealt with |
| `disclosure.tsx` | Folded settings that show their value, and open by themselves when a field in them is wrong |
| `row-menu.tsx` | What is done now and then on the page of one record; not for rows |
| `list-toolbar.tsx`, `use-url-filters.ts`, `search.ts` | Search and the filter sheet, filters that stay in the address, and matching on words and amounts |
| `in-use-window.tsx` | Why a client or trade name that is on invoices can not be deleted |
| `toast.tsx` | Says what was done, with an undo where one exists |
| `use-leave-guard.ts` | Asks before a changed invoice is left by a link, the back button or closing the tab. Leave after a save with its `done()` |
| `invoices/use-invoice-actions.tsx` | Everything that can be done with an invoice, on its own page and in the form: mail, PDF, paid, sent, delete |
| `invoices/invoice-pdf.tsx`, `invoices/missing-list.tsx` | The invoice as a PDF on screen, and what is still missing with a link to where it is filled in |
| `document-window.tsx`, `pdf-view.tsx` | Contracts, receipts and invoices on screen (`lib/pdfjs.ts`) |

## Rules
- Green is only for the one main action of a page and for where you are. Only what needs attention gets a colour (`fin-danger`), always with a word.
- Before something is added to a screen: is it always needed, needed after opening, or already there? See `DESIGN.md`.
- Amounts are typed with a comma or a point through `parseAmount`; what cannot be read is an error at the field, never another number.
- Status, late and payment terms come from `backend/src/shared/cashflow.ts`; do not derive them again here.
- After a failed save the first wrong field gets the focus.
- Chart colours are checked for colour blindness on `#171717`. The chart works by touch, mouse and arrow keys and has a table view.
- `cashflow-pdf-builder.tsx` makes the PDF for both the preview and the mail.
- The backend keeps when an invoice and its last reminder were mailed (`mailedAt`, `remindedAt`). Which text a mail gets is in `invoices/email-text.ts`; whether it is a reminder is `isReminder` in the shared rules.
- One word for one thing: "Versturen" for sending, "uiterste betaaldatum" for the due date, "Openstaand" for sent and not paid.
