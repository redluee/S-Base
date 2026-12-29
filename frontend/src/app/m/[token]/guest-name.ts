"use client";

import { useSyncExternalStore } from "react";

const KEY = "photos.guestName";
export const GUEST_NAME_MAX = 60;

const listeners = new Set<() => void>();
let memory = "";

export function readGuestName(): string {
  try {
    return window.localStorage.getItem(KEY) ?? memory;
  } catch {
    return memory;
  }
}

function writeGuestName(name: string): void {
  memory = name;
  try {
    window.localStorage.setItem(KEY, name);
  } catch {
    // Private browsing may refuse storage; the name then lasts as long as the page.
  }
  for (const listener of listeners) listener();
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function useGuestName(): [string, (name: string) => void] {
  return [useSyncExternalStore(subscribe, readGuestName, () => ""), writeGuestName];
}
