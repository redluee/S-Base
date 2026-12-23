"use client";

import { createContext, useContext } from "react";
import type { ListsData } from "./engine/data";
import type { ListsIndex } from "./engine/selectors";
import type { ListsActions, LoadStatus } from "./store-types";

export interface ListsStore {
  data: ListsData;
  index: ListsIndex;
  status: LoadStatus;
  error: string | null;
  offline: boolean;
  pending: boolean;
  busy: ReadonlySet<string>;
  undo: { visible: boolean; seconds: number; run: () => void };
  actions: ListsActions;
}

export const ListsContext = createContext<ListsStore | null>(null);

export function useLists(): ListsStore {
  const store = useContext(ListsContext);
  if (!store) throw new Error("useLists must be used inside the Lijstjes page");
  return store;
}
