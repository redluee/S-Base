/** Long enough for a window to be gone and the page to be drawn again. */
const CATCH_MS = 600;

/**
 * For when what had the focus goes away, such as the row of a record that was deleted or the window that was just saved.
 * The page needs a few frames for that, so the focus is caught whenever it falls back to the page itself.
 */
export function catchFocus(target: () => HTMLElement | null | undefined) {
  const until = performance.now() + CATCH_MS;
  const look = () => {
    if (!document.activeElement || document.activeElement === document.body) target()?.focus({ preventScroll: true });
    if (performance.now() < until) requestAnimationFrame(look);
  };
  requestAnimationFrame(look);
}
