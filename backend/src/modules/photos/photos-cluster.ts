import { type Coordinates, coordinatesOf, distanceKm, wallClockMs } from "./photos-geo";

export const TRIP_DISTANCE_KM = 60;
export const TRIP_GAP_HOURS = 120;
export const TRIP_MIN_PHOTOS = 5;
export const OCCASION_MIN_PHOTOS = 12;
export const OCCASION_WINDOW_HOURS = 10;
export const OCCASION_GAP_HOURS = 3;
export const INHERIT_HOURS = 6;
export const HOME_YEARS = 2;
const HOME_CELL_DEGREES = 0.25;
const HOUR = 3_600_000;

export interface ClusterPoint {
  id: string;
  takenAt: string;
  lat: number | null;
  lon: number | null;
  casual: boolean;
}

export interface Cluster {
  kind: "trip" | "occasion";
  ids: string[];
  startAt: string;
  endAt: string;
}

interface Timed {
  point: ClusterPoint;
  time: number;
  location: Coordinates | null;
}

const MESSAGING_NAME = /^(IMG|VID)-\d{8}-WA\d+/i;
const CASUAL_HINT = /screen[ _-]?shot|schermafbeelding|screen[ _-]?record|schermopname|whatsapp/i;

export function isCasual(asset: { camera: string | null; name: string; folder: string | null }): boolean {
  if (asset.camera) return false;
  return MESSAGING_NAME.test(asset.name) || CASUAL_HINT.test(asset.name) || CASUAL_HINT.test(asset.folder ?? "");
}

export function findHome(points: ClusterPoint[]): Coordinates | null {
  const located = points.flatMap((point) => {
    const location = point.casual ? null : coordinatesOf(point);
    return location ? [{ takenAt: point.takenAt, location }] : [];
  });
  if (located.length === 0) return null;
  const latest = located.reduce((top, item) => (item.takenAt > top ? item.takenAt : top), "");
  const since = `${Number(latest.slice(0, 4)) - HOME_YEARS}${latest.slice(4)}`;
  const cells = new Map<string, { row: number; column: number; days: Map<string, Coordinates> }>();
  for (const { takenAt, location } of located) {
    if (takenAt < since) continue;
    const row = Math.floor(location.lat / HOME_CELL_DEGREES);
    const column = Math.floor(location.lon / HOME_CELL_DEGREES);
    const key = `${row}:${column}`;
    let cell = cells.get(key);
    if (!cell) {
      cell = { row, column, days: new Map() };
      cells.set(key, cell);
    }
    cell.days.set(takenAt.slice(0, 10), location);
  }
  let best: { days: Map<string, Coordinates>; total: number; own: number } | null = null;
  for (const cell of cells.values()) {
    const days = new Map<string, Coordinates>();
    for (let row = -1; row <= 1; row++) {
      for (let column = -1; column <= 1; column++) {
        for (const [day, location] of cells.get(`${cell.row + row}:${cell.column + column}`)?.days ?? []) {
          days.set(day, location);
        }
      }
    }
    for (const [day, location] of cell.days) days.set(day, location);
    const own = cell.days.size;
    if (!best || days.size > best.total || (days.size === best.total && own > best.own)) {
      best = { days, total: days.size, own };
    }
  }
  if (!best) return null;
  const all = [...best.days.values()];
  return {
    lat: all.reduce((sum, item) => sum + item.lat, 0) / all.length,
    lon: all.reduce((sum, item) => sum + item.lon, 0) / all.length,
  };
}

function inheritLocations(items: Timed[]): void {
  const sources = items.filter((item) => item.location && !item.point.casual);
  let next = 0;
  for (const item of items) {
    if (item.location) continue;
    while (next < sources.length && sources[next].time < item.time) next++;
    let nearest: Timed | undefined;
    for (const source of [sources[next - 1], sources[next]]) {
      if (!source || Math.abs(source.time - item.time) > INHERIT_HOURS * HOUR) continue;
      if (!nearest || Math.abs(source.time - item.time) < Math.abs(nearest.time - item.time)) nearest = source;
    }
    if (nearest) item.location = coordinatesOf(nearest.point);
  }
}

function splitOnGap(items: Timed[], hours: number): Timed[][] {
  const runs: Timed[][] = [];
  for (const item of items) {
    const run = runs.at(-1);
    if (run && item.time - run[run.length - 1].time <= hours * HOUR) run.push(item);
    else runs.push([item]);
  }
  return runs;
}

function densest(run: Timed[], hours: number): number {
  let best = 0;
  let from = 0;
  for (let to = 0; to < run.length; to++) {
    while (run[to].time - run[from].time > hours * HOUR) from++;
    best = Math.max(best, to - from + 1);
  }
  return best;
}

function tripRuns(items: Timed[], isAway: (item: Timed) => boolean): Timed[][] {
  const runs: Timed[][] = [];
  let open: Timed[] | null = null;
  for (const item of items) {
    if (item.point.casual || !item.location) continue;
    if (!isAway(item)) {
      open = null;
      continue;
    }
    if (open && item.time - open[open.length - 1].time <= TRIP_GAP_HOURS * HOUR) open.push(item);
    else {
      open = [item];
      runs.push(open);
    }
  }
  return runs.filter((run) => run.length >= TRIP_MIN_PHOTOS);
}

export function clusterPhotos(points: ClusterPoint[], home: Coordinates | null = findHome(points)): Cluster[] {
  const items: Timed[] = points
    .map((point) => ({ point, time: wallClockMs(point.takenAt), location: coordinatesOf(point) }))
    .filter((item) => !Number.isNaN(item.time))
    .sort((a, b) => a.time - b.time || a.point.id.localeCompare(b.point.id));
  inheritLocations(items);
  const isAway = (item: Timed) => !!home && !!item.location && distanceKm(home, item.location) > TRIP_DISTANCE_KM;
  const used = new Set<Timed>();
  const clusters: Cluster[] = [];

  const collect = (kind: Cluster["kind"], core: Timed[], joins: (item: Timed) => boolean) => {
    const from = core[0].time;
    const to = core[core.length - 1].time;
    const members = new Set(core);
    for (let at = lowerBound(items, from); at < items.length && items[at].time <= to; at++) {
      if (!used.has(items[at]) && joins(items[at])) members.add(items[at]);
    }
    const sorted = [...members].sort((a, b) => a.time - b.time || a.point.id.localeCompare(b.point.id));
    for (const item of sorted) used.add(item);
    clusters.push({
      kind,
      ids: sorted.map((item) => item.point.id),
      startAt: sorted[0].point.takenAt,
      endAt: sorted[sorted.length - 1].point.takenAt,
    });
  };

  for (const run of tripRuns(items, isAway)) collect("trip", run, (item) => !item.location || isAway(item));

  const nearby = items.filter((item) => !used.has(item) && !item.point.casual && !isAway(item));
  for (const run of splitOnGap(nearby, OCCASION_GAP_HOURS)) {
    if (densest(run, OCCASION_WINDOW_HOURS) < OCCASION_MIN_PHOTOS) continue;
    collect("occasion", run, (item) => item.point.casual && !isAway(item));
  }
  return clusters.sort((a, b) => a.startAt.localeCompare(b.startAt));
}

function lowerBound(items: Timed[], time: number): number {
  let low = 0;
  let high = items.length;
  while (low < high) {
    const middle = (low + high) >> 1;
    if (items[middle].time < time) low = middle + 1;
    else high = middle;
  }
  return low;
}
