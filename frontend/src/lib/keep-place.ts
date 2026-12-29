/** A finger or a wheel moves less than this in one step; only a program moves the page further at once. */
const JUMP_PX = 100;
const LONGEST_REFRESH_MS = 20_000;

let stopKeeping: (() => void) | null = null;

/** Whether the page was sent to its top, instead of being scrolled there. */
export const isJumpToTop = (from: number, to: number) => to === 0 && from > JUMP_PX;

/**
 * Call this right before `router.refresh()`. When the query in the address was changed without a navigation, as filters
 * do, Next.js takes the refreshed page for a new one and scrolls to its top. This puts the place back before it is drawn.
 */
export function keepPlace() {
  stopKeeping?.();
  const { href } = window.location;
  // Going back first puts the page where it was. Until that is drawn, the place is still the one of the page before.
  let place = 0;
  const measuring = requestAnimationFrame(() => requestAnimationFrame(() => (place = window.scrollY)));

  function onScroll() {
    if (window.location.href !== href) return stop();
    const from = place;
    place = window.scrollY;
    if (!isJumpToTop(from, place)) return;
    stop();
    window.scrollTo({ top: from, behavior: "instant" });
  }
  function stop() {
    window.removeEventListener("scroll", onScroll);
    clearTimeout(timer);
    cancelAnimationFrame(measuring);
    stopKeeping = null;
  }

  const timer = setTimeout(stop, LONGEST_REFRESH_MS);
  window.addEventListener("scroll", onScroll, { passive: true });
  stopKeeping = stop;
}
