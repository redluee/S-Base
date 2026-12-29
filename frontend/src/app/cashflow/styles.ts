/** The outer element of every cashflow page, so titles and edges stay in place while switching between pages. */
export const PAGE = "mx-auto w-full max-w-5xl space-y-6 px-4 py-6 sm:px-6";

export const CARD = "rounded-xl bg-card ring-1 ring-foreground/10";

export const FOCUS =
  "outline-none focus-visible:ring-2 focus-visible:ring-brand focus-visible:ring-offset-2 focus-visible:ring-offset-background";

const BUTTON = `h-9 cursor-pointer px-3.5 pointer-coarse:h-11 ${FOCUS}`;

/** The one action a page is about. */
export const PRIMARY_BUTTON = `${BUTTON} bg-brand font-semibold text-zinc-950 hover:bg-brand-hover`;
/** Goes with `variant="outline"`. */
export const SECONDARY_BUTTON = `${BUTTON} text-foreground`;
/** A small action inside a card or next to a heading. */
export const TEXT_BUTTON = `inline-flex min-h-9 cursor-pointer items-center gap-1.5 rounded-lg px-2 text-sm font-medium text-muted-foreground transition-colors hover:bg-secondary hover:text-foreground disabled:pointer-events-none disabled:opacity-50 max-sm:min-h-11 pointer-coarse:min-h-11 ${FOCUS}`;

export const SECTION_TITLE = "text-base font-medium text-foreground";

/** One record in a list: its content on the left, its menu on the right. */
export const ROW = "flex items-center gap-1 pr-2 transition-colors hover:bg-secondary/40 sm:gap-2";
/** Inside the row, because the card cuts off what falls outside it. */
export const ROW_FOCUS = "rounded-md outline-none focus-visible:ring-2 focus-visible:ring-brand focus-visible:ring-inset";
