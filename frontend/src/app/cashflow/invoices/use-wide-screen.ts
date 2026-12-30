"use client";

import { useSyncExternalStore } from "react";

/** The `xl` of Tailwind: room for a document next to a form, and for a record next to its list. */
const QUERY = "(min-width: 80rem)";

function subscribe(onChange: () => void): () => void {
  const query = window.matchMedia(QUERY);
  query.addEventListener("change", onChange);
  return () => query.removeEventListener("change", onChange);
}

export const isWideScreen = () => window.matchMedia(QUERY).matches;

/** For what is too much work to make and then hide with a class. Neither is true until the page knows. */
export const useWideScreen = () => useSyncExternalStore(subscribe, isWideScreen, () => false);
export const useNarrowScreen = () => useSyncExternalStore(subscribe, () => !isWideScreen(), () => false);
