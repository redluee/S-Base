export interface VisibleArea {
  top: number;
  height: number;
}

/** Less than this is a toolbar that moves, not a keyboard. */
const KEYBOARD_MIN = 120;

export function visibleArea(
  pageHeight: number,
  viewport: { height: number; offsetTop: number; scale: number },
): VisibleArea | null {
  if (Math.abs(viewport.scale - 1) > 0.01 || pageHeight - viewport.height < KEYBOARD_MIN) return null;
  return { top: Math.max(0, Math.round(viewport.offsetTop)), height: Math.round(viewport.height) };
}
