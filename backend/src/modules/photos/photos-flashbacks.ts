import { sqlite } from "../../db/client";
import { today } from "../../shared/dates";
import type { PhotoFlashback } from "../../types/photos";
import { isCasual } from "./photos-cluster";
import { assetsByIds, VISIBLE } from "./photos-load";

export const FLASHBACK_MIN_DAY = 3;
export const FLASHBACK_LIMIT = 20;
const DAY_MS = 86_400_000;

interface Candidate {
  id: string;
  takenAt: string;
  favorite: number;
  camera: string | null;
  name: string;
  folder: string | null;
  place: string | null;
}

const COLUMNS = "a.id, a.taken_at AS takenAt, a.favorite, a.camera, a.original_name AS name, a.folder, p.name AS place";
const FROM = "photo_assets a LEFT JOIN photo_places p ON p.id = a.place_id";

const shift = (day: string, days: number): string =>
  new Date(Date.parse(`${day}T00:00:00Z`) + days * DAY_MS).toISOString().slice(0, 10);

const inYear = (year: number, day: string): string => {
  const candidate = `${year}${day.slice(4)}`;
  return day.endsWith("-02-29") && new Date(`${candidate}T00:00:00Z`).getUTCMonth() !== 1 ? `${year}-02-28` : candidate;
};

function pick(candidates: Candidate[]): Candidate[] {
  const real = candidates.filter((candidate) => !isCasual(candidate));
  const pool = real.length > 0 ? real : candidates;
  if (pool.length <= FLASHBACK_LIMIT) return pool;
  const favorites = pool.filter((item) => item.favorite).slice(0, FLASHBACK_LIMIT);
  const others = pool.filter((item) => !favorites.includes(item));
  const room = FLASHBACK_LIMIT - favorites.length;
  const spread = Array.from({ length: room }, (_, at) => others[Math.floor((at * others.length) / room)]);
  return [...favorites, ...spread].sort((a, b) => a.takenAt.localeCompare(b.takenAt));
}

function commonPlace(candidates: Candidate[]): string | null {
  const counts = new Map<string, number>();
  for (const { place } of candidates) if (place) counts.set(place, (counts.get(place) ?? 0) + 1);
  return [...counts].sort((a, b) => b[1] - a[1])[0]?.[0] ?? null;
}

export class PhotosFlashbacks {
  list(userId: number, date: string = today()): PhotoFlashback[] {
    const first = sqlite
      .query<{ first: string | null }, [number]>(
        `SELECT min(a.taken_at) AS first FROM photo_assets a WHERE a.user_id = ? AND ${VISIBLE}`,
      )
      .get(userId)?.first;
    if (!first) return [];
    const year = Number(date.slice(0, 4));
    const found: PhotoFlashback[] = [];
    for (let past = year - 1; past >= Number(first.slice(0, 4)); past--) {
      const day = inYear(past, date);
      let candidates = this.between(userId, day, shift(day, 1));
      if (candidates.length < FLASHBACK_MIN_DAY) candidates = this.between(userId, shift(day, -1), shift(day, 2));
      if (candidates.length === 0) continue;
      found.push(this.flashback(userId, `day-${day}`, "day", year - past, commonPlace(candidates), candidates));
    }
    return [...this.events(userId, date), ...found].sort(
      (a, b) => a.yearsAgo - b.yearsAgo || (a.kind === b.kind ? 0 : a.kind === "event" ? -1 : 1),
    );
  }

  private events(userId: number, date: string): PhotoFlashback[] {
    const weekday = (new Date(`${date}T00:00:00Z`).getUTCDay() + 6) % 7;
    const monday = shift(date, -weekday);
    const week = new Set(Array.from({ length: 7 }, (_, at) => shift(monday, at).slice(5)));
    const year = Number(date.slice(0, 4));
    return sqlite
      .query<{ id: string; title: string; startAt: string }, [number, string]>(
        "SELECT id, title, start_at AS startAt FROM photo_events WHERE user_id = ? AND status = 'confirmed' AND start_at < ? ORDER BY start_at DESC",
      )
      .all(userId, `${year}-01-01`)
      .filter((event) => week.has(event.startAt.slice(5, 10)))
      .flatMap((event) => {
        const candidates = sqlite
          .query<Candidate, [string]>(
            `SELECT ${COLUMNS} FROM ${FROM} WHERE a.event_id = ? AND ${VISIBLE} ORDER BY a.taken_at`,
          )
          .all(event.id);
        if (candidates.length === 0) return [];
        const ago = year - Number(event.startAt.slice(0, 4));
        return [this.flashback(userId, `event-${event.id}`, "event", ago, event.title || null, candidates)];
      });
  }

  private between(userId: number, from: string, to: string): Candidate[] {
    return sqlite
      .query<Candidate, [number, string, string]>(
        `SELECT ${COLUMNS} FROM ${FROM} WHERE a.user_id = ? AND ${VISIBLE} AND a.taken_at >= ? AND a.taken_at < ? ORDER BY a.taken_at`,
      )
      .all(userId, from, to);
  }

  private flashback(
    userId: number,
    id: string,
    kind: PhotoFlashback["kind"],
    yearsAgo: number,
    title: string | null,
    candidates: Candidate[],
  ): PhotoFlashback {
    const assets = assetsByIds(
      userId,
      pick(candidates).map((candidate) => candidate.id),
    );
    return { id, kind, yearsAgo, title, date: candidates[0].takenAt.slice(0, 10), assets };
  }
}
