export const UNDO_WINDOW_MS = 5000;
export const UNDO_STACK_LIMIT = 20;

export interface UndoState<E> {
  entries: E[];
  deadline: number | null;
}

export const emptyUndo: UndoState<never> = { entries: [], deadline: null };

export function pushUndo<E>(state: UndoState<E>, entry: E, now: number, keyOf: (entry: E) => string | number): UndoState<E> {
  const key = keyOf(entry);
  const entries = [...state.entries.filter((e) => keyOf(e) !== key), entry].slice(-UNDO_STACK_LIMIT);
  return { entries, deadline: now + UNDO_WINDOW_MS };
}

export function popUndo<E>(state: UndoState<E>, now: number): { state: UndoState<E>; entry: E | null } {
  if (isExpired(state, now)) return { state: emptyUndo, entry: null };
  const entry = state.entries.at(-1) ?? null;
  const entries = state.entries.slice(0, -1);
  return { state: { entries, deadline: entries.length > 0 ? now + UNDO_WINDOW_MS : null }, entry };
}

export function isExpired<E>(state: UndoState<E>, now: number): boolean {
  return state.deadline === null || now >= state.deadline;
}

export function expireUndo<E>(state: UndoState<E>, now: number): UndoState<E> {
  return state.entries.length > 0 && isExpired(state, now) ? emptyUndo : state;
}

export function secondsLeft<E>(state: UndoState<E>, now: number): number {
  if (state.deadline === null || state.entries.length === 0) return 0;
  return Math.max(0, Math.min(UNDO_WINDOW_MS / 1000, Math.ceil((state.deadline - now) / 1000)));
}

export function undoVisible<E>(state: UndoState<E>, now: number): boolean {
  return state.entries.length > 0 && !isExpired(state, now);
}
