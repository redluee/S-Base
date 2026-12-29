type Listener = (startedAt: number) => void;

let lastStarted = 0;
const listeners = new Set<Listener>();

/** Numbers the requests of this tab in the order in which they start. */
export function startRequest(): number {
  lastStarted += 1;
  return lastStarted;
}

export function lastStartedRequest(): number {
  return lastStarted;
}

export function announceSaved(startedAt: number): void {
  for (const listener of listeners) listener(startedAt);
}

/** Calls the listener after every change the server accepted. Returns the function that stops it. */
export function onSaved(listener: Listener): () => void {
  listeners.add(listener);
  return () => void listeners.delete(listener);
}
