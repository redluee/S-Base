"use client";

import { useSyncExternalStore } from "react";

/** The `lg` of Tailwind: room for a document next to a form. */
const QUERY = "(min-width: 64rem)";

function subscribe(onChange: () => void): () => void {
  const query = window.matchMedia(QUERY);
  query.addEventListener("change", onChange);
  return () => query.removeEventListener("change", onChange);
}

/** For what is too much work to make and then hide with a class. */
export const useWideScreen = () => useSyncExternalStore(subscribe, () => window.matchMedia(QUERY).matches, () => false);
