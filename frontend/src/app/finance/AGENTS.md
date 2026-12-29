# Frontend Finance Module Guide

Design: follow `DESIGN.md` in this folder (not the root "Signal Panel"). Tokens are Tailwind utilities from `finance.css`; never use hex literals. Join classes with `cx()` from `ui.tsx`, not `cn()`.

## Route

`/finance` is one page (`page.tsx` → `client.tsx`) with five screens chosen by `?tab=`: `overview` (default), `activity`, `subscriptions`, `accounts`, `settings`. Legacy `?tab=transactions` maps to `activity`, `?tab=import` to `settings` (`lib/finance-tabs.ts`). `/finance/subscriptions` redirects to the subscriptions tab. `layout.tsx` wraps the module in the `fin-bg` canvas, Inter, and `data-fin` (reduced-motion scope).

## Shell (`client.tsx`)

Owns: header (dot, "Financiën", today's date, refresh progress), tab state (pushState + slide transition), data loading, the period selection shared by Overview and Activity, the shared transaction cache, the global toast, the bottom nav, load errors, and the empty screen (no accounts: shown on every tab except Settings, worded "Alle gegevens verwijderd" right after a wipe; header and bottom nav stay).

Loading: `financeApi.data()`, `subscriptions()` and `dashboard(period, date, start)` are three independent resources (each with its own stale-response guard; the previous value stays visible while reloading). A period change refetches only the dashboard. Targeted reloads: `refreshData()`, `refreshReport()`, `refreshSubscriptions()`; `refresh()` reloads all three and invalidates the transaction cache.

Transactions (`use-finance-transactions.ts`, `useFinanceTransactions(start, end)`): one cache keyed by the report's `startDate|endDate`, each range fetched once (all pages, `FINANCE_TRANSACTION_PAGE_SIZE_MAX`), responses from before an invalidation dropped, last 8 ranges kept. Screens get `transactions` + `invalidateTransactions()` as props and never fetch `/finance/transactions` for the period themselves:

```tsx
// Activity: always needs them
useEffect(() => transactions.load(), [transactions.load]);
// Overview: only while scrubbing
useEffect(() => { if (scrubbing) transactions.load(); }, [scrubbing, transactions.load]);
// entries: transactions.entries (null until loaded), transactions.loading, transactions.error (retry = invalidateTransactions())
```

## Screen contract (`screen-types.ts`)

Each screen is one file exporting one component, rendered by the shell:

| File | Component | Props |
|---|---|---|
| `overview.tsx` | `Overview` | `OverviewProps` |
| `activity.tsx` | `Activity` | `ActivityProps` |
| `subscriptions.tsx` | `Subscriptions` | `SubscriptionsProps` |
| `accounts.tsx` | `Accounts` | `AccountsProps` |
| `settings.tsx` | `Settings` | `SettingsProps` |

`FinanceScreenProps` (all screens): `data`, `report` (dashboard for the selected period; stays on the old period until the new one arrives), `subscriptions`, `today`, `earliest` (earliest data date), `loading` (any shell request in flight), `refresh()` (all + invalidate transactions), `refreshData()`, `refreshReport()`, `refreshSubscriptions()`, `transactions` (`FinanceTransactionsState`: `start`, `end`, `entries: FinanceTransaction[] | null`, `loading`, `error`, `load()`), `invalidateTransactions()`, `toast(message)`, `goTo(tab)`. All refresh functions reject on failure.
Overview/Activity add `period` (`FinancePeriodSelection`), `periodLabel`, `periodSelector` (ready-made `<PeriodSelector/>`; place it per the design).
Settings adds `wipe()` (calls `financeApi.reset()`, reloads, shows the toast and the empty screen).

Screens render their own sheets with `<Sheet>`; there is no global sheet state. After a mutation reload only what changed, then `toast(...)`:

| Mutation | Call |
|---|---|
| account appearance, budget setting | `refreshData()` (+ `refreshReport()` if the dashboard shows it, e.g. budget) |
| subscription add/edit/delete/toggle | `refreshSubscriptions()` + `invalidateTransactions()` |
| import, transaction edits | `refresh()` |
| wipe | `wipe()` |

## Primitives

| File | Exports |
|---|---|
| `ui.tsx` | `Action` (pill button; variants default/primary, outline/secondary, ghost, destructive, danger; sizes default/sm/lg/icon), `RoundButton`, `Field`, `Select({ tone: "raised" \| "surface" })` (native select; `raised` in cards/sheets, `surface` on the page canvas), `selectVariant(tone)` (its classes), `FieldTone`, `Notice`, `ScreenTitle`, `EmptyNote`, `errorText`, `cx`, class strings `panel`, `inputClass`, `fieldLabelClass` |
| `@/components/motion/use-press.ts`, `use-reduced-motion.ts` | `usePress(disabled?)`, `mergePress(press, props)`, `useReducedMotion()`; shared with movies |
| `segmented.tsx` | `Segmented<T>({ label, options, value, onChange, tone: "accent" \| "neutral" })` |
| `period-selector.tsx` | `PeriodSelector({ value, onChange, today, earliest, disabled? })`. Custom mode: two day inputs (Van / Tot en met), no presets, at least `FINANCE_CUSTOM_PERIOD_MIN_DAYS` (7) inclusive days, not after today, inline Dutch error; only valid ranges reach `onChange`. |
| `use-finance-transactions.ts` | `useFinanceTransactions(start, end, loadPage?)` → `{ transactions, invalidate }`, `FinanceTransactionsState` (shell only; screens use the props) |
| `sheet.tsx` | `Sheet({ open, onClose, title, caption?, icon?, initialFocus?, children })` |
| `toast.tsx` | `useToast()`, `Toast` (shell only; screens use the `toast` prop) |
| `bottom-nav.tsx` | `BottomNav` (shell only; portalled, lifted by `bottomGap` when the visible viewport is shorter than the layout viewport) |
| `shapes.tsx` | `ShapeIcon({ shape, className })`, `financeShapes` |
| `loading-state.tsx` | `FinanceSkeleton`, `FinanceProgress` |
| `account-icon.tsx` | `AccountIcon`, `accountShapePaths`, `accountIconTones`, `accountColorClass` (colour → `text-fin-acct-*` class; paint with `currentColor`). Account icons are shapes, not Lucide icons |
| `account-pop.ts` | `usePop()` (springy pop for account glyphs in Accounts and the editor sheet) |
| `use-tween.ts` | `useTween`, `mixNumber`, `mixList`, `sameList` (JS number/series tweens for figures and the chart) |

## Screen parts

| File | Exports | Used by |
|---|---|---|
| `balance-chart.tsx` | `BalanceChart`, `ScrubState` (balance line with scrub) | Overview |
| `budget-card.tsx` | `BudgetCard` | Overview |
| `overview-notice.tsx` | `NoticeRow({ tone: "info" \| "warn" })` (one-line context: incomplete data, history, scope) | Overview |
| `activity-search.tsx` | `ActivitySearch` (name field focused on open; optional filters as icon buttons, only the one in use expanded; in/out and sort/group move into icons while search is open). Active search covers all history through Activity's own `useFinanceTransactions` and hides the period selector | Activity |
| `activity-row.tsx` | `ActivityRow` (row with inline detail toggle) | Activity |
| `breakdown-sheet.tsx` | `BreakdownSheet` (income/spending per counterparty) | Overview |
| `subscription-row.tsx` | `SubscriptionRow`, `SubscriptionRowActions` | Subscriptions |
| `subscription-payments.tsx` | `SubscriptionPayments` (full payment history, newest first, paged from the newest end) | `subscription-row.tsx` |
| `add-subscription.tsx` | `AddSubscriptionSheet` | Subscriptions |
| `account-editor-sheet.tsx` | `AccountEditorSheet` (display name, shape, colour) | Accounts |
| `account-history.tsx` | `AccountHistory` (expanded card: the account's all-time daily balance chart) | Accounts |
| `use-accounts-dashboard.ts` | `useAccountsDashboard(period, today, data, enabled)` (the all-time dashboard Accounts loads itself; stale guard, retry) | Accounts |
| `budget-setting.tsx` | `BudgetSetting` | Settings |
| `import-card.tsx` | `ImportCard` (upload, preview, import state machine) | Settings |
| `import-stages.tsx` | `ImportIdle`, `ImportOrderSelect`, `ImportDone`, `ImportProgress` | `import-card.tsx` |
| `import-preview.tsx` | `ImportPreview` (file summary, per-source mapping, review hints, import action) | `import-card.tsx` |
| `import-source.tsx` | `ImportSource`, `ImportHint` (per bank account mapping and day selection) | `import-preview.tsx` |
| `wipe-sheet.tsx` | `WipeSheet` (hold-to-confirm reset) | Settings |

`subscriptions/page.tsx` only redirects to `/finance?tab=subscriptions`.

## Helpers (`lib/`)

| File | Purpose |
|---|---|
| `finance-format.ts` | **all** money, count and date formatting (see below) |
| `finance.ts` | `parseMoney`, `moneyInput` (editable amount), `financePeriodEnd` |
| `finance-period.ts` | `FinancePeriodSelection` (`from`/`to` are inclusive YYYY-MM-DD days), `initialPeriodSelection`, `periodQuery`, `customRange`, `customRangeError(from, to, today)` (i18n key or null), `stepBounds`, `stepPeriod`, `earliestFinanceDate`, `periodLabel` |
| `finance-transactions.ts` | `loadFinanceTransactions(start, end, loadPage, cancelled?)` (all pages; null when cancelled), `transactionRangeKey` |
| `finance-tabs.ts` | tab list, `?tab=` parsing (incl. legacy tabs), hrefs, slide direction |
| `finance-overview.ts` | total text, figure fitting, chart scale (lowest balance on the bottom edge, top gridline = highest balance rounded up, 2–5 evenly spaced ticks)/paths, scrubbing, budget days/percent, easings |
| `finance-viewport.ts` | `bottomGap` (lift for the bottom nav when a mobile toolbar hides part of the layout viewport) |
| `finance-overview-notices.ts` | Overview notice rules: `latestDataDate`, `missingBalanceAccounts`, `historyNotice`, `activityScope` |
| `finance-history.ts` | daily balance points and per-day transactions (`historyTransactionsByDate`) for the Overview chart |
| `finance-breakdown.ts` | breakdown items and share percentages |
| `finance-activity.ts` | Activity filtering, sorting, grouping, totals |
| `finance-search.ts` | Activity search: name, amount range (unsigned), day or date range, payment type |
| `finance-subscriptions.ts` | cadences, upcoming payments, ordering, counts, payment history paging (`loadLatestPayments`, `loadOlderPayments`) |
| `finance-accounts.ts` | account cards, totals and per-account balance series for the Accounts screen |
| `finance-settings.ts` | budget stepper/input parsing, hold-to-wipe progress, confirm word |
| `finance-import.ts` | file reading/format detection, import choices, selections and review |

Each has a `*.test.ts` next to it.

### Formatting (`lib/finance-format.ts`)

Amounts are **never** rounded to whole euros, anywhere, except chart axis tick labels. The sign always comes from the value (true minus `−`), so a negative balance can not render as positive. Do not write local `Intl` formatters in screens.

| Export | Output | Replaces |
|---|---|---|
| `formatMoney(cents \| null)` | `€ 1.234,56`, `−€ 12,05`, `—` | `money` (`finance.ts`), `wholeMoney`/`exactMoney` (`finance-overview.ts`) when the value is a balance |
| `formatAbsMoney(cents)` | `€ 12,05` (no sign; for a figure whose sign is shown elsewhere, e.g. "Uitgaven") | `wholeMoney`, `exactMoney`, `money(Math.abs(...))` |
| `formatSignedMoney(cents, { zero: "plain" \| "plus" })` | `+€ 12,05`, `−€ 3,50`, `€ 0,00` / `+€ 0,00` | `signedMoney` (`finance-overview.ts` and `finance-activity.ts`), `signedWholeMoney` |
| `formatOutgoingMoney(cents)` | `−€ 45,99` for any sign, `€ 0,00` | hand-built `"−" + money(...)` |
| `formatAxisMoney(cents)` | `€850`, `€12,4k`, `−€1,2k` — axis ticks ONLY | `shortMoney` |
| `formatCount(n)` | `1.234` | local `toLocaleString("nl-NL")` (`activity.tsx`) |
| `formatDayLabel(date)` | `vr 23 okt 2026` | `longDayLabel` (`finance-overview.ts`) |
| `formatDayMonth(date)` | `23 okt` | local `dayMonth` formatters (`finance-overview.ts` `chartEdgeLabels`) |
| `formatDayMonthYear(date)` | `23 okt 2026` | `shortDateLabel`, local `dayMonthYear` (`activity.tsx`) |
| `formatNumericDate(date \| null)` | `23-10-2026`, `—` | `dateLabel` |
| `formatMonthLabel(month)` | `oktober 2026` | `monthLabel` |
| `formatShortMonthLabel(month)` | `okt 2026` | `shortMonthLabel`, local `monthYear` formatters |
| `formatMonthName(month)` | `oktober` | — |
| `formatDateRange(from, to)` | `3 – 9 okt 2026`, `28 sep – 9 okt 2026`, `28 dec 2025 – 9 jan 2026` | — |
| `MINUS`, `EMPTY_VALUE` | `−`, `—` | literal characters |

Date helpers take `YYYY-MM-DD` (months also `YYYY-MM`) and return `—` for null/invalid input.

## Backend contract notes

- `PUT /finance/accounts/:id/appearance` with `{ name, icon, color }` (all nullable) sets the display name, shape and colour (`FinanceAccountAppearanceInput`; shapes and colours from `financeAccountIcons` / `financeAccountColors` in `@backend/shared/finance`). Accounts expose `originalName` when renamed. Migration `0057_finance_account_appearance.sql`.
- `GET /finance/transactions` accepts optional `pageSize` (up to `FINANCE_TRANSACTION_PAGE_SIZE_MAX`) and `period`; `GET /finance/breakdown` also accepts `period`. With `period=custom` (and on `GET /finance/dashboard?period=custom&start=&date=`) the inclusive range must be at least `FINANCE_CUSTOM_PERIOD_MIN_DAYS` (7) days, else 400 `{ error: "finance.customPeriodTooShort", minDays: 7 }`; an unknown period answers `finance.invalidPeriod`.
- `POST /finance/subscriptions/merge-many` with `{ ids: string[] (≥ 2), name? }` merges several subscriptions in one call (`financeApi.mergeManySubscriptions`). There is no pairwise merge endpoint.
- `FinanceTransaction.counterpartyAccountId` is set on internal transfers whose other side is a known account.
- `FinanceActivity.accounts` gives income/spending per account for the period.

`FinanceTransaction.method` is the payment type (`financeTransactionMethods`), read at import from the ING `Code`/`Mutatiesoort` columns or CAMT `BkTxCd` (`modules/finance/transaction-method.ts`). It is absent for rows imported before migration `0066`; re-importing the same file fills it.

## Translations

`lib/finance-lang.ts` (shared + shell + period keys, incl. `finance.customPeriodTooShort` with `{minDays}`, also the backend error key), `lib/finance-import-lang.ts`, and one file per screen: `finance-overview-lang.ts`, `finance-activity-lang.ts`, `finance-subscriptions-lang.ts`, `finance-accounts-lang.ts`, `finance-settings-lang.ts`.

## Rules

- Anything `position: fixed` must portal to `document.body` (the screen wrapper animates `translate`). Add `data-fin=""` and `font-fin-sans` on the portal root.
- JS-driven tweens check `useReducedMotion()`.
- Shared rules (statuses, cadences, icons, `FINANCE_CUSTOM_PERIOD_MIN_DAYS`, `financePeriodDays`) come from `@backend/shared/finance`, API types from `@backend/types/finance`.
- Money and dates only through `lib/finance-format.ts`; never `Math.abs` before formatting a balance.
