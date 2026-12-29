import { useEffect, type RefObject } from "react";

const FOCUSABLE =
  'a[href], button:not([disabled]), input:not([disabled]):not([type="hidden"]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

type TabEvent = Pick<KeyboardEvent, "key" | "shiftKey" | "preventDefault">;

// Keeps Tab inside an open sheet or card: past the last control comes the first, and back.
export function cycleFocus(event: TabEvent, container: HTMLElement | null): void {
  if (event.key !== "Tab" || !container) return;
  const items = [...container.querySelectorAll<HTMLElement>(FOCUSABLE)].filter(
    (item) => item.offsetParent !== null && !item.closest("[inert]"),
  );
  if (items.length === 0) return;
  const first = items[0];
  const last = items[items.length - 1];
  const active = document.activeElement;
  if (event.shiftKey && (active === first || active === container)) {
    event.preventDefault();
    last.focus();
  } else if (!event.shiftKey && active === last) {
    event.preventDefault();
    first.focus();
  }
}

// For a card or overlay that exists only while it is open: takes the focus, holds it, and
// gives it back to what opened it. The container needs tabIndex={-1}. After closing with a finger
// or the mouse the opener gets no focus ring, also when something was typed in the card before.
export function useFocusTrap(container: RefObject<HTMLElement | null>): void {
  useEffect(() => {
    const el = container.current;
    if (!el) return;
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    let byPointer = false;
    const onPointerDown = () => {
      byPointer = true;
    };
    const onKeyDown = (event: KeyboardEvent) => {
      byPointer = false;
      cycleFocus(event, el);
    };
    if (!el.contains(opener)) el.focus({ preventScroll: true });
    el.addEventListener("keydown", onKeyDown);
    window.addEventListener("pointerdown", onPointerDown, true);
    return () => {
      el.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("pointerdown", onPointerDown, true);
      const options: FocusOptions & { focusVisible?: boolean } = { preventScroll: true };
      if (byPointer) options.focusVisible = false;
      if (opener?.isConnected && !el.contains(opener)) opener.focus(options);
    };
  }, [container]);
}
