"use client";

import { useEffect, useRef } from "react";
import { focusQuickAdd } from "./shared/quick-add";
import type { ListsUi } from "./lists-ui";

function isTyping(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  return target.isContentEditable || target.tagName === "INPUT" || target.tagName === "TEXTAREA" || target.tagName === "SELECT";
}

export function useListsKeys(ui: ListsUi, listId: string | null): void {
  const ref = useRef({ ui, listId });
  useEffect(() => {
    ref.current = { ui, listId };
  });

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      const { ui: current, listId: open } = ref.current;
      if (event.ctrlKey || event.metaKey || event.altKey || isTyping(event.target)) return;
      if (event.key === "Escape" && open && !current.overlayOpen) {
        current.closeList();
        return;
      }
      if (event.shiftKey || current.overlayOpen) return;
      if (event.key === "/") {
        event.preventDefault();
        current.openSearch();
      } else if (event.key.toLowerCase() === "n" && open) {
        event.preventDefault();
        focusQuickAdd();
        current.openQuickAdd({ listId: open }, "instant");
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);
}
