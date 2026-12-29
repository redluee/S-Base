export type Swipe = "next" | "previous" | "close" | null;

export function classifySwipe(dx: number, dy: number): Swipe {
  if (Math.abs(dx) > 60 && Math.abs(dx) > Math.abs(dy) * 1.2) return dx < 0 ? "next" : "previous";
  if (dy > 100 && dy > Math.abs(dx) * 1.2) return "close";
  return null;
}

export interface Zoom {
  scale: number;
  x: number;
  y: number;
}

export const NO_ZOOM: Zoom = { scale: 1, x: 0, y: 0 };

/** Keeps the zoomed picture from being dragged further than its overflow. */
export function clampZoom(zoom: Zoom, width: number, height: number): Zoom {
  const scale = Math.min(5, Math.max(1, zoom.scale));
  if (scale === 1) return NO_ZOOM;
  const maxX = (width * (scale - 1)) / 2;
  const maxY = (height * (scale - 1)) / 2;
  return { scale, x: Math.min(maxX, Math.max(-maxX, zoom.x)), y: Math.min(maxY, Math.max(-maxY, zoom.y)) };
}

/** Scales towards a point given relative to the centre of the stage. */
export function zoomAt(zoom: Zoom, scale: number, px: number, py: number): Zoom {
  const factor = scale / zoom.scale;
  return { scale, x: px - (px - zoom.x) * factor, y: py - (py - zoom.y) * factor };
}
