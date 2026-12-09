import { moneyInput, parseMoney } from "./finance";

/** The budget −/+ buttons move the budget by €50. */
export const BUDGET_STEP_CENTS = 5000;
/** How long the wipe button must be held. */
export const WIPE_HOLD_MS = 2000;

/** Steps the monthly budget by one €50 step. No budget plus one step starts at €50; minus keeps no budget. */
export function stepBudget(cents: number | null, direction: 1 | -1): number | null {
  if (cents === null) return direction > 0 ? BUDGET_STEP_CENTS : null;
  return Math.max(0, cents + direction * BUDGET_STEP_CENTS);
}

/** Input text for a budget: empty for no budget, whole euros without decimals ("3000"), else "3000,50". */
export function budgetInputText(cents: number | null): string {
  if (cents === null) return "";
  return cents % 100 === 0 ? String(cents / 100) : moneyInput(cents);
}

/** Parses the budget input. Empty means no budget. Accepts "€", spaces and a comma or point for cents. */
export function parseBudgetInput(text: string): number | null {
  const value = text.replace(/[€\s]/g, "");
  if (!value) return null;
  const cents = parseMoney(value);
  if (cents < 0) throw new Error("finance.budget.nonnegative");
  return cents;
}

/** Fraction (0–1) of a press-and-hold that started at `start`. */
export function holdProgress(start: number | null, now: number, duration = WIPE_HOLD_MS): number {
  if (start === null) return 0;
  return Math.min(1, Math.max(0, (now - start) / duration));
}

/** True when the typed confirmation matches the confirm word, ignoring case and surrounding spaces. */
export function matchesConfirmWord(input: string, word: string): boolean {
  return input.trim().toLocaleUpperCase("nl-NL") === word.toLocaleUpperCase("nl-NL");
}

/** Month total shown under the budget: budget plus fixed costs (subscriptions); null without a budget. */
export function budgetMonthlyTotal(budgetCents: number | null, subscriptionMonthlyCents: number): number | null {
  return budgetCents === null ? null : budgetCents + subscriptionMonthlyCents;
}

export interface Debouncer<T> {
  /** (Re)starts the delay with the latest value. */
  schedule(value: T): void;
  /** Runs the pending value now (no-op when nothing is pending). */
  flush(): void;
  /** Drops the pending value. */
  cancel(): void;
  pending(): boolean;
}

export interface DebounceTimers {
  set: (run: () => void, delay: number) => unknown;
  clear: (handle: unknown) => void;
}

const browserTimers: DebounceTimers = {
  set: (run, delay) => setTimeout(run, delay),
  clear: (handle) => clearTimeout(handle as ReturnType<typeof setTimeout>),
};

/** Debounces `run`; unlike a bare timeout the pending value can be flushed (unmount, tab hidden, pagehide). */
export function createDebouncer<T>(
  run: (value: T) => void,
  delay: number,
  timers: DebounceTimers = browserTimers,
): Debouncer<T> {
  let handle: unknown = null;
  let waiting: { value: T } | null = null;
  const cancel = () => {
    if (handle !== null) timers.clear(handle);
    handle = null;
    waiting = null;
  };
  const flush = () => {
    const next = waiting;
    cancel();
    if (next) run(next.value);
  };
  return {
    schedule(value) {
      cancel();
      waiting = { value };
      handle = timers.set(flush, delay);
    },
    flush,
    cancel,
    pending: () => waiting !== null,
  };
}
