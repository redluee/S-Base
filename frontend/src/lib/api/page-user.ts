import { PAGE_USER_HEADER } from "@backend/shared/session";

// The browser shares one login between its tabs. A tab that was opened as one user would otherwise
// go on writing in the account of whoever logged in later, so every request says who the page is for
// and the backend refuses it when that is no longer the user of the session.
interface PageUserState {
  id: number | null;
  changed: boolean;
}

let state: PageUserState = { id: null, changed: false };
const listeners = new Set<() => void>();

function update(next: PageUserState): void {
  if (next.id === state.id && next.changed === state.changed) return;
  state = next;
  for (const listener of listeners) listener();
}

export const pageUserId = (): number | null => state.id;
export const pageUserChanged = (): boolean => state.changed;

export function setPageUser(id: number | null): void {
  update({ id, changed: false });
}

export function markPageUserChanged(): void {
  update({ ...state, changed: true });
}

export function onPageUserChange(listener: () => void): () => void {
  listeners.add(listener);
  return () => void listeners.delete(listener);
}

export function pageUserHeaders(): Record<string, string> {
  return state.id === null ? {} : { [PAGE_USER_HEADER]: String(state.id) };
}
