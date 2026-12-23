"use client";

import { useSyncExternalStore } from "react";

export function columnsFor(width: number): number {
  if (width >= 1100) return 4;
  if (width >= 700) return 3;
  return 2;
}

function subscribe(listener: () => void): () => void {
  window.addEventListener("resize", listener);
  return () => window.removeEventListener("resize", listener);
}

export function useColumns(): number {
  return useSyncExternalStore(subscribe, () => columnsFor(window.innerWidth), () => 2);
}

export function distribute<T>(rows: T[], columns: number): T[][] {
  const out: T[][] = Array.from({ length: columns }, () => []);
  rows.forEach((row, i) => out[i % columns].push(row));
  return out;
}
