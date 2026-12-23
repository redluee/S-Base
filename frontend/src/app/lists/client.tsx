"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import type { ListKind } from "@backend/shared/lists";
import type { ListsSnapshot } from "@backend/types/lists";
import { InlineAlert } from "@/components/ui/inline-alert";
import type { SheetOrigin } from "@/components/motion/sheet-morph";
import { Home } from "./home/home";
import { ListHost } from "./home/list-host";
import { leaveList, pushList, useListRoute } from "./home/wall-route";
import { cardSpecFor } from "./list-views";
import { ListsContext } from "./lists-context";
import { ListsUiContext, type ListsUi, type QuickAddRequest } from "./lists-ui";
import { CompletionProvider } from "./shared/completion";
import { GroupSheet } from "./shared/group-sheet";
import { ItemCard } from "./shared/item-card";
import { ListSheet } from "./shared/list-sheet";
import { QuickAdd } from "./shared/quick-add";
import { SearchOverlay } from "./shared/search-overlay";
import { useListsKeys } from "./use-lists-keys";
import { useListsStore } from "./use-lists-store";

type Overlay = { kind: "none" } | { kind: "search" } | { kind: "listSheet" } | { kind: "groups" };

interface ListSheetState {
  nonce: number;
  listId: string | null;
  origin: SheetOrigin | "instant" | null;
  initialKind: ListKind | null;
}

interface QuickAddState {
  open: boolean;
  request: QuickAddRequest | null;
  origin: SheetOrigin | "instant" | null;
}

export function ListsClient({ initial, userId }: { initial: ListsSnapshot | null; userId: number }) {
  const store = useListsStore(initial, userId);
  const routeId = useListRoute();
  const [listOrigin, setListOrigin] = useState<DOMRect | null>(null);
  const [overlay, setOverlay] = useState<Overlay>({ kind: "none" });
  const [listSheet, setListSheet] = useState<ListSheetState>({ nonce: 0, listId: null, origin: null, initialKind: null });
  const [groupsFor, setGroupsFor] = useState<string | null>(null);
  const [quickAdd, setQuickAdd] = useState<QuickAddState>({ open: false, request: null, origin: null });
  const [card, setCard] = useState<{ id: string; origin: DOMRect | null } | null>(null);
  const routeRef = useRef(routeId);
  useEffect(() => {
    routeRef.current = routeId;
  });

  const overlayOpen = overlay.kind !== "none" || quickAdd.open || card !== null;

  const ui = useMemo<ListsUi>(
    () => ({
      openList: (id, origin = null) => {
        setListOrigin(origin);
        pushList(id);
      },
      closeList: leaveList,
      openQuickAdd: (request, origin = "instant") => setQuickAdd({ open: true, request, origin }),
      openItem: (id, origin) => setCard({ id, origin }),
      openSearch: () => setOverlay({ kind: "search" }),
      openListSheet: (listId, origin = "instant", initialKind) => {
        setListSheet((state) => ({ nonce: state.nonce + 1, listId, origin, initialKind: initialKind ?? null }));
        setOverlay({ kind: "listSheet" });
      },
      openGroups: (listId) => {
        setGroupsFor(listId);
        setOverlay({ kind: "groups" });
      },
      closeOverlays: () => {
        setOverlay({ kind: "none" });
        setQuickAdd((state) => ({ ...state, open: false }));
        setCard(null);
      },
      overlayOpen,
      quickAddOpen: quickAdd.open,
    }),
    [overlayOpen, quickAdd.open],
  );

  useListsKeys(ui, routeId);
  const close = () => setOverlay({ kind: "none" });
  const closeQuickAdd = () => setQuickAdd((state) => ({ ...state, open: false }));
  const closeCard = useCallback(() => setCard(null), []);
  const missing = useCallback(() => leaveList(), []);

  return (
    <ListsContext.Provider value={store}>
      <ListsUiContext.Provider value={ui}>
        <CompletionProvider>
          <div inert={routeId !== null} aria-hidden={routeId !== null}>
            <Home />
          </div>
          <ListHost routeId={routeId} origin={listOrigin} onMissing={missing} />

          {store.error && (
            <button type="button" onClick={store.actions.clearError} className="fixed inset-x-4 top-4 z-[70] mx-auto block max-w-md text-left">
              <InlineAlert className="bg-card">{store.error}</InlineAlert>
            </button>
          )}

          <QuickAdd open={quickAdd.open} request={quickAdd.request} origin={quickAdd.origin} onClose={closeQuickAdd} />
          <ListSheet
            open={overlay.kind === "listSheet"}
            nonce={listSheet.nonce}
            listId={listSheet.listId}
            initialKind={listSheet.initialKind}
            origin={listSheet.origin}
            onClose={close}
            onCreated={(list) => ui.openList(list.id)}
            onDeleted={(list) => routeRef.current === list.id && leaveList()}
          />
          <GroupSheet open={overlay.kind === "groups"} listId={groupsFor} onClose={close} />
          <SearchOverlay
            open={overlay.kind === "search"}
            onClose={close}
            onPick={(hit) => {
              close();
              if (routeRef.current !== hit.listId) ui.openList(hit.listId);
              if (hit.itemId) setCard({ id: hit.itemId, origin: null });
            }}
          />
          <ItemCard itemId={card?.id ?? null} origin={card?.origin ?? null} spec={cardSpecFor} onClose={closeCard} />
        </CompletionProvider>
      </ListsUiContext.Provider>
    </ListsContext.Provider>
  );
}
