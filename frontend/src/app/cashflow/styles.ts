/** What gets the focus stays clear of the header and of what floats at the bottom. */
const CLEAR_FOCUS = "[&_:is(a,button,input,select)]:scroll-mt-22 [&_:is(a,button,input,select)]:scroll-mb-28";
/**
 * The outer element of every cashflow page. One column up to a tablet, with room at the bottom for the floating
 * navigation; from `lg` on all of the width next to the sidebar, which the page divides with `COLUMNS`.
 */
export const PAGE = `cf-page mx-auto flex w-full max-w-[720px] flex-col gap-5 px-4 pt-6 pb-32 sm:px-6 lg:max-w-none lg:gap-6 lg:px-0 lg:pt-0 lg:pb-16 ${CLEAR_FOCUS}`;
/** Two parts next to each other, from `xl` on: next to the sidebar there is no room for them before that. Give the widths with `xl:grid-cols-[…]`. */
export const COLUMNS = "flex flex-col gap-5 lg:gap-6 xl:grid xl:items-start";
/** A part that stays in view while the other one scrolls. */
export const STICKY = "xl:sticky xl:top-25";

export const CARD = "rounded-fin-card bg-fin-surface";
/** Rows that belong together: one rounded block with a thin gap between the rows. */
export const GROUP = "flex flex-col gap-0.5 overflow-hidden rounded-fin-group";

export const FOCUS = "fin-focus outline-none";
/** Inside a block that cuts off what falls outside it. */
export const INSET_FOCUS = "outline-none focus-visible:outline-2 focus-visible:outline-solid focus-visible:-outline-offset-2 focus-visible:outline-fin-accent";

/** Cut off at the edge, except when the text of the browser is so large that little would be left of it. */
export const ONE_LINE = "truncate max-[19rem]:overflow-visible max-[19rem]:text-wrap max-[19rem]:wrap-anywhere";

/** Gives way under a finger and springs back. */
export const PRESS = "cf-press";
const BUTTON = `h-11 cursor-pointer rounded-full border-0 px-5 text-sm active:not-aria-[haspopup]:translate-y-0 ${PRESS} ${FOCUS}`;

/** The one action a page is about. */
export const PRIMARY_BUTTON = `${BUTTON} bg-fin-accent font-bold text-fin-accent-ink hover:bg-brand-hover`;
/** Goes with `variant="outline"`. */
export const SECONDARY_BUTTON = `${BUTTON} bg-fin-raised font-semibold text-fin-fg hover:bg-fin-line dark:bg-fin-raised dark:hover:bg-fin-line`;
/** A small action next to a heading or under a list. */
export const TEXT_BUTTON = `inline-flex min-h-11 cursor-pointer items-center gap-1.5 rounded-full px-3 text-sm font-semibold text-fin-subtle transition-colors hover:text-fin-fg disabled:pointer-events-none disabled:opacity-50 ${FOCUS}`;
/** A round button with only an icon; always give it an `aria-label`. */
export const ROUND_BUTTON = `relative flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full bg-fin-surface text-fin-fg hover:bg-fin-raised ${PRESS} ${FOCUS}`;

export const SECTION_TITLE = "fin-eyebrow text-fin-subtle";

/** What a row lies on: one step lighter than the page, and also than a window. */
export const ROW_TONE = "bg-fin-surface in-[[role=dialog]]:bg-fin-inset";
/** One line of a list that opens something: see `list-row.tsx`. */
export const ROW = `flex min-h-16 w-full cursor-pointer items-center gap-x-4 gap-y-1 max-[19rem]:flex-wrap px-4 py-3 text-left transition-colors ${ROW_TONE} hover:bg-fin-raised in-[[role=dialog]]:hover:bg-fin-raised ${INSET_FOCUS}`;
