/** Largest gap a browser toolbar can leave; anything taller is the on-screen keyboard, which the nav stays behind. */
const MAX_TOOLBAR_GAP = 160;

/**
 * Pixels to lift a bottom-fixed element so it stays on screen when the layout viewport reaches below
 * the visible one (mobile toolbars shown after a programmatic scroll). 0 when zoomed in or for the keyboard.
 */
export function bottomGap(layoutHeight: number, visibleHeight: number, visibleTop: number, scale: number): number {
  if (Math.abs(scale - 1) > 0.01) return 0;
  const gap = Math.round(layoutHeight - visibleHeight - visibleTop);
  return gap > 0 && gap <= MAX_TOOLBAR_GAP ? gap : 0;
}
