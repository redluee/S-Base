/** The outer element of every cashflow page. The room at the bottom is for the floating navigation. */
export const PAGE = "mx-auto flex w-full max-w-[720px] flex-col gap-5 px-4 pt-6 pb-32 sm:px-6";

export const CARD = "rounded-fin-card bg-fin-surface";
/** Rows that belong together: one rounded block with a thin gap between the rows. */
export const GROUP = "flex flex-col gap-0.5 overflow-hidden rounded-fin-group";

export const FOCUS = "fin-focus outline-none";
/** Inside a block that cuts off what falls outside it. */
export const INSET_FOCUS = "outline-none focus-visible:outline-2 focus-visible:outline-solid focus-visible:-outline-offset-2 focus-visible:outline-fin-accent";

const PRESS = "transition-[scale,color,background-color,opacity] duration-200 active:scale-[0.96]";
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
export const ROW = `flex min-h-16 w-full cursor-pointer items-center gap-4 px-4 py-3 text-left transition-colors ${ROW_TONE} hover:bg-fin-raised in-[[role=dialog]]:hover:bg-fin-raised ${INSET_FOCUS}`;

/** Old name, gone once every screen uses `list-row.tsx`. */
export const ROW_FOCUS = INSET_FOCUS;
