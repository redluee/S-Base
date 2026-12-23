"use client";

import { createContext, useContext } from "react";
import type { ItemInput } from "./store-types";
import type { ItemStatus, ListKind } from "@backend/shared/lists";
import type { SheetOrigin } from "@/components/motion/sheet-morph";

export interface QuickAddRequest {
  listId: string;
  groupId?: string | null;
  status?: ItemStatus;
  at?: "start" | "end";
  parse?: (line: string) => ItemInput;
  placeholder?: string;
}

export interface ListsUi {
  openList: (id: string, origin?: DOMRect | null) => void;
  closeList: () => void;
  openQuickAdd: (request: QuickAddRequest, origin?: SheetOrigin | "instant") => void;
  openItem: (itemId: string, origin: DOMRect | null) => void;
  openSearch: () => void;
  openListSheet: (listId: string | null, origin?: SheetOrigin | "instant", kind?: ListKind) => void;
  openGroups: (listId: string) => void;
  closeOverlays: () => void;
  overlayOpen: boolean;
  quickAddOpen: boolean;
}

export const ListsUiContext = createContext<ListsUi | null>(null);

export function useListsUi(): ListsUi {
  const ui = useContext(ListsUiContext);
  if (!ui) throw new Error("useListsUi must be used inside the Lijstjes page");
  return ui;
}
