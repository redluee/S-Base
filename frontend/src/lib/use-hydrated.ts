import { useSyncExternalStore } from "react";

const subscribe = () => () => {};

// False while React takes over the HTML from the server, true from then on. Anything read
// from the device (localStorage, the clock) may only be shown once this is true.
export function useHydrated(): boolean {
  return useSyncExternalStore(
    subscribe,
    () => true,
    () => false
  );
}
