import { useEffect } from "react";
import { isIOS } from "./platform";

export interface ScrollArea {
  scrollTop: number;
  scrollHeight: number;
  clientHeight: number;
  scrollWidth: number;
  clientWidth: number;
}

/** Whether a scroller can take a finger move itself; if not, the page behind the sheet would move. */
export function takesMove(area: ScrollArea, dx: number, dy: number): boolean {
  if (Math.abs(dx) > Math.abs(dy)) return area.scrollWidth > area.clientWidth;
  const room = area.scrollHeight - area.clientHeight;
  if (room <= 0) return false;
  return dy > 0 ? area.scrollTop > 0 : area.scrollTop < room - 1;
}

/** Looks past the sheet itself, because a menu or a question on top of it is not inside it. */
function scrollsInside(target: EventTarget | null, dx: number, dy: number): boolean {
  if (!(target instanceof Element)) return false;
  if (target.matches('input[type="range"]')) return true;
  for (let el: Element | null = target; el && el !== document.body; el = el.parentElement) {
    const { overflowX, overflowY } = getComputedStyle(el);
    const overflow = Math.abs(dx) > Math.abs(dy) ? overflowX : overflowY;
    if ((overflow === "auto" || overflow === "scroll") && takesMove(el, dx, dy)) return true;
  }
  return false;
}

function blockTouchScroll(): () => void {
  let start: { x: number; y: number } | null = null;
  let allowed: boolean | null = null;
  const onStart = (event: TouchEvent) => {
    const touch = event.touches[0];
    start = event.touches.length === 1 ? { x: touch.clientX, y: touch.clientY } : null;
    allowed = null;
  };
  const onMove = (event: TouchEvent) => {
    if (!start || event.touches.length !== 1) return;
    const touch = event.touches[0];
    // The browser decides at the first move who scrolls, so later moves follow that answer.
    allowed ??= scrollsInside(event.target, touch.clientX - start.x, touch.clientY - start.y);
    if (!allowed && event.cancelable) event.preventDefault();
  };
  document.addEventListener("touchstart", onStart, { passive: true, capture: true });
  document.addEventListener("touchmove", onMove, { passive: false, capture: true });
  return () => {
    document.removeEventListener("touchstart", onStart, { capture: true });
    document.removeEventListener("touchmove", onMove, { capture: true });
  };
}

function hideOverflow(): () => void {
  const { documentElement: root, body } = document;
  const { overflow } = root.style;
  const padding = body.style.paddingRight;
  const scrollbar = window.innerWidth - root.clientWidth;
  root.style.overflow = "hidden";
  if (scrollbar > 0) body.style.paddingRight = `${scrollbar}px`;
  return () => {
    root.style.overflow = overflow;
    body.style.paddingRight = padding;
  };
}

/**
 * Keeps the page still behind an open sheet. On iOS `overflow: hidden` on the page does not stop a finger, and
 * fixed elements can then scroll away with the page, so there the finger moves themselves are stopped.
 */
export function useScrollLock(active: boolean): void {
  useEffect(() => {
    if (!active) return;
    return isIOS(navigator) ? blockTouchScroll() : hideOverflow();
  }, [active]);
}
