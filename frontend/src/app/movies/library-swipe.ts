export const SWIPE_ENGAGE_PX = 10;
export const SWIPE_TRIGGER_MIN_PX = 88;
export const SWIPE_TRIGGER_RATIO = 0.3;
export const SWIPE_FLICK_VELOCITY = 0.6;
export const SWIPE_FLICK_MIN_PX = 40;

export type SwipeOutcome = "left" | "right" | null;

/** A drag engages once it moves mostly sideways. */
export function shouldEngage(dx: number, dy: number): boolean {
  return Math.abs(dx) >= SWIPE_ENGAGE_PX && Math.abs(dx) > Math.abs(dy) * 1.5;
}

export function swipeThreshold(width: number): number {
  return Math.max(SWIPE_TRIGGER_MIN_PX, width * SWIPE_TRIGGER_RATIO);
}

/** Offset while dragging: only directions with a handler move, with resistance beyond `max`. */
export function clampOffset(dx: number, max: number, allowLeft: boolean, allowRight: boolean): number {
  if ((dx < 0 && !allowLeft) || (dx > 0 && !allowRight)) return 0;
  const size = Math.abs(dx);
  const eased = size <= max ? size : max + (size - max) * 0.25;
  return Math.sign(dx) * eased;
}

/** What a release does: past the threshold, or a quick flick past a minimum distance, triggers that side. */
export function resolveSwipe(offset: number, threshold: number, velocity = 0): SwipeOutcome {
  const flick = Math.abs(velocity) >= SWIPE_FLICK_VELOCITY && Math.abs(offset) >= SWIPE_FLICK_MIN_PX;
  if (offset <= -threshold || (flick && offset < 0 && velocity < 0)) return "left";
  if (offset >= threshold || (flick && offset > 0 && velocity > 0)) return "right";
  return null;
}
