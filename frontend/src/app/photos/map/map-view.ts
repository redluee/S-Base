/** Screen position = world position × scale + offset. */
export interface MapView {
  scale: number;
  x: number;
  y: number;
}

export interface Point {
  x: number;
  y: number;
}

export interface Size {
  width: number;
  height: number;
}

export interface Pin extends Point {
  id: string;
  count: number;
}

export interface Cluster extends Point {
  key: string;
  count: number;
  ids: string[];
}

/** Side of the square world the map is projected into. */
export const WORLD = 1000;
export const MAX_SCALE = 300;

const minScale = ({ width, height }: Size) => Math.max(width, height) / WORLD;

const clampAxis = (offset: number, length: number, world: number) =>
  world <= length ? (length - world) / 2 : Math.min(0, Math.max(length - world, offset));

/** Keeps the world filling the viewport. */
export function clampView(view: MapView, size: Size): MapView {
  const scale = Math.min(MAX_SCALE, Math.max(minScale(size), view.scale));
  return { scale, x: clampAxis(view.x, size.width, WORLD * scale), y: clampAxis(view.y, size.height, WORLD * scale) };
}

export function zoomAt(view: MapView, factor: number, at: Point, size: Size): MapView {
  const scale = Math.min(MAX_SCALE, Math.max(minScale(size), view.scale * factor));
  const ratio = scale / view.scale;
  return clampView({ scale, x: at.x - (at.x - view.x) * ratio, y: at.y - (at.y - view.y) * ratio }, size);
}

/** A view that shows every point with room for its pin; `maxScale` stops a single point from filling the screen. */
export function fitView(points: Point[], size: Size, padding = 72, maxScale = 40): MapView {
  if (points.length === 0) return clampView({ scale: 0, x: 0, y: 0 }, size);
  const xs = points.map((point) => point.x);
  const ys = points.map((point) => point.y);
  const [left, right, top, bottom] = [Math.min(...xs), Math.max(...xs), Math.min(...ys), Math.max(...ys)];
  const room = (length: number, span: number) => (span > 0 ? Math.max(1, length - padding * 2) / span : maxScale);
  const scale = Math.max(minScale(size), Math.min(maxScale, room(size.width, right - left), room(size.height, bottom - top)));
  return clampView(
    { scale, x: size.width / 2 - ((left + right) / 2) * scale, y: size.height / 2 - ((top + bottom) / 2) * scale },
    size,
  );
}

/** Joins pins that would overlap at this scale; the pin with most photos gives the cluster its place. */
export function clusterPins(pins: Pin[], scale: number, radius = 56): Cluster[] {
  const clusters: Cluster[] = [];
  const biggestFirst = [...pins].sort((a, b) => b.count - a.count || a.id.localeCompare(b.id));
  for (const pin of biggestFirst) {
    const near = clusters.find((cluster) => Math.hypot(cluster.x - pin.x, cluster.y - pin.y) * scale < radius);
    if (near) {
      near.count += pin.count;
      near.ids.push(pin.id);
    } else {
      clusters.push({ key: pin.id, x: pin.x, y: pin.y, count: pin.count, ids: [pin.id] });
    }
  }
  return clusters;
}
