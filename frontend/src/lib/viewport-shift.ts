/** Smaller differences come from bouncing at the end of a page or a toolbar that moves, and settle by themselves. */
const MIN_SHIFT = 80;

/** Pixels between the bottom that fixed elements use and the bottom of the screen; 0 when they agree or the page is zoomed. */
export function viewportShift(
  fixedBottom: number,
  visible: { height: number; offsetTop: number; scale: number },
): number {
  if (Math.abs(visible.scale - 1) > 0.01) return 0;
  const shift = Math.round(visible.offsetTop + visible.height - fixedBottom);
  return shift >= MIN_SHIFT ? shift : 0;
}
