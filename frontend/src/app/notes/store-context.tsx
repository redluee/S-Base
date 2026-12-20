"use client";

import { createContext, useContext } from "react";
import type { NotesStore } from "./store-types";

export const NotesStoreContext = createContext<NotesStore | null>(null);

export function useStore(): NotesStore {
  const store = useContext(NotesStoreContext);
  if (!store) throw new Error("NotesStoreContext missing");
  return store;
}
