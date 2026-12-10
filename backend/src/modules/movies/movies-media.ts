import type { Database } from "bun:sqlite";
import type { CatalogConnection } from "./catalog-db";
import { ftsTitles } from "./catalog-fts";
import type { CatalogMediaRow, MediaStatus } from "./catalog-schema";
import type { FetchLike } from "./movies-import-tsv";
import { runBulkLookups, TmdbBackoff } from "./movies-media-bulk";
import { type TmdbCredentials, type TmdbMovie, type TmdbResult, tmdbFind } from "./movies-media-tmdb";

export type { TmdbCredentials } from "./movies-media-tmdb";
export { TMDB_API_BASE } from "./movies-media-tmdb";
export { TmdbBackoff } from "./movies-media-bulk";

export const DETAIL_MEDIA_TIMEOUT_MS = 3000;
export const MISSING_RECHECK_MS = 30 * 24 * 60 * 60 * 1000;
export const ERROR_RECHECK_MS = 24 * 60 * 60 * 1000;
export const QUEUE_CONCURRENCY = 4;
export const BULK_CONCURRENCY = 8;
export const BULK_REQUESTS_PER_SECOND = 40;
export const BULK_MAX_ATTEMPTS = 5;

export type MovieMedia = Omit<CatalogMediaRow, "tconst">;

export interface MoviesMediaOptions {
  fetch?: FetchLike;
  credentials?: TmdbCredentials;
  now?: () => number;
}

export interface MediaBulkOptions {
  limit: number;
  onProgress?: (done: number, total: number) => void;
  concurrency?: number;
  requestsPerSecond?: number;
}

export interface MediaBulkResult {
  checked: number;
  found: number;
  missing: number;
  errors: number;
}

interface MediaRecord {
  tconst: string;
  tmdb_id: number | null;
  title_en: string | null;
  overview: string | null;
  language: string | null;
  backdrop_path: string | null;
  poster_path: string | null;
  status: MediaStatus;
  checked_at: number;
}

interface FtsRow {
  id: number;
  title: string;
  original_title: string;
}

const EMPTY_MOVIE: TmdbMovie = {
  tmdbId: null,
  titleEn: null,
  overview: null,
  language: null,
  backdropPath: null,
  posterPath: null,
};

const UPSERT_SQL = `INSERT OR REPLACE INTO movie_media
  (tconst, tmdb_id, title_en, overview, language, backdrop_path, poster_path, status, checked_at)
  VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`;
const FTS_SQL = "INSERT INTO movies_fts (movies_fts, rowid, title, original_title, title_en) VALUES (?, ?, ?, ?, ?)";
const FTS_INSERT_SQL = "INSERT INTO movies_fts (rowid, title, original_title, title_en) VALUES (?, ?, ?, ?)";

function credentialsFromEnv(): TmdbCredentials {
  return { apiKey: process.env.TMDB_API_KEY || undefined, readToken: process.env.TMDB_READ_ACCESS_TOKEN || undefined };
}

function toMedia(record: MediaRecord): MovieMedia {
  return {
    tmdbId: record.tmdb_id,
    titleEn: record.title_en,
    overview: record.overview,
    language: record.language,
    backdropPath: record.backdrop_path,
    posterPath: record.poster_path,
    status: record.status,
    checkedAt: record.checked_at,
  };
}

export function isMediaFresh(record: Pick<MediaRecord, "status" | "checked_at">, now: number): boolean {
  if (record.status === "found") return true;
  const interval = record.status === "missing" ? MISSING_RECHECK_MS : ERROR_RECHECK_MS;
  return now - record.checked_at < interval;
}

export class MoviesMedia {
  readonly fetcher: FetchLike;
  readonly credentials: TmdbCredentials;
  readonly backoff = new TmdbBackoff();
  private readonly now: () => number;
  private readonly attempts = new Map<string, number>();
  private readonly inflight = new Map<string, Promise<MovieMedia | null>>();
  private readonly queue: string[] = [];
  private readonly queued = new Set<string>();
  private workers = 0;
  private idleWaiters: (() => void)[] = [];

  constructor(
    readonly connection: CatalogConnection,
    options: MoviesMediaOptions = {},
  ) {
    this.fetcher = options.fetch ?? ((input, init) => fetch(input, init));
    this.credentials = options.credentials ?? credentialsFromEnv();
    this.now = options.now ?? Date.now;
  }

  enabled(): boolean {
    return Boolean(this.credentials.apiKey || this.credentials.readToken);
  }

  cached(tconst: string): MovieMedia | null {
    const record = this.record(this.connection.sqlite(), tconst);
    return record ? toMedia(record) : null;
  }

  async lookup(tconst: string, timeoutMs: number = DETAIL_MEDIA_TIMEOUT_MS): Promise<MovieMedia | null> {
    try {
      const record = this.record(this.connection.sqlite(), tconst);
      if ((record && isMediaFresh(record, this.now())) || !this.enabled()) return record ? toMedia(record) : null;
      let timer: ReturnType<typeof setTimeout> | undefined;
      const timeout = new Promise<undefined>((resolve) => {
        timer = setTimeout(() => resolve(undefined), timeoutMs);
      });
      const result = await Promise.race([this.check(tconst), timeout]);
      clearTimeout(timer);
      if (result !== undefined) return result;
      return record ? toMedia(record) : null;
    } catch {
      return null;
    }
  }

  queueMissing(tconsts: string[]): void {
    if (!this.enabled() || tconsts.length === 0) return;
    try {
      for (const tconst of this.needingCheck(tconsts)) {
        if (this.queued.has(tconst) || this.inflight.has(tconst)) continue;
        this.enqueue(tconst);
      }
      this.drain();
    } catch {
      return;
    }
  }

  private enqueue(tconst: string): void {
    this.queued.add(tconst);
    this.queue.push(tconst);
  }

  private drain(): void {
    while (this.workers < QUEUE_CONCURRENCY && this.queue.length > 0) {
      this.workers++;
      void this.work();
    }
  }

  private retryLater(tconst: string, retryAfter: number): void {
    this.backoff.pause(retryAfter);
    const attempts = (this.attempts.get(tconst) ?? 0) + 1;
    if (attempts >= BULK_MAX_ATTEMPTS) {
      this.attempts.delete(tconst);
      return;
    }
    this.attempts.set(tconst, attempts);
    if (!this.queued.has(tconst)) this.enqueue(tconst);
  }

  whenIdle(): Promise<void> {
    if (this.workers === 0 && this.inflight.size === 0) return Promise.resolve();
    return new Promise((resolve) => this.idleWaiters.push(resolve));
  }

  async enrichBulk(options: MediaBulkOptions): Promise<MediaBulkResult> {
    const sqlite = this.connection.sqlite();
    const result: MediaBulkResult = { checked: 0, found: 0, missing: 0, errors: 0 };
    if (!sqlite || !this.enabled()) return result;
    const now = this.now();
    const tconsts = sqlite
      .query<{ tconst: string }, [number, number, number]>(
        `SELECT m.tconst FROM movies m LEFT JOIN movie_media md ON md.tconst = m.tconst
         WHERE md.tconst IS NULL OR (md.status = 'missing' AND md.checked_at <= ?) OR (md.status = 'error' AND md.checked_at <= ?)
         ORDER BY m.imdb_votes DESC, m.tconst LIMIT ?`,
      )
      .all(now - MISSING_RECHECK_MS, now - ERROR_RECHECK_MS, Math.max(0, Math.floor(options.limit)))
      .map((row) => row.tconst);
    const outcomes = runBulkLookups(tconsts, (tconst) => tmdbFind(this.fetcher, tconst, this.credentials), {
      concurrency: options.concurrency ?? BULK_CONCURRENCY,
      requestsPerSecond: options.requestsPerSecond ?? BULK_REQUESTS_PER_SECOND,
      maxAttempts: BULK_MAX_ATTEMPTS,
      backoff: this.backoff,
      onOutcome: (tconst, outcome) => {
        const status = this.store(tconst, outcome);
        result.checked++;
        if (status === "found") result.found++;
        else if (status === "missing") result.missing++;
        else result.errors++;
        options.onProgress?.(result.checked, tconsts.length);
      },
    });
    await outcomes;
    return result;
  }

  private check(tconst: string): Promise<MovieMedia | null> {
    const pending = this.inflight.get(tconst);
    if (pending) return pending;
    if (this.backoff.paused()) {
      if (!this.queued.has(tconst)) this.enqueue(tconst);
      this.drain();
      return Promise.resolve(this.cached(tconst));
    }
    const promise = tmdbFind(this.fetcher, tconst, this.credentials)
      .then((outcome) => {
        if (outcome.kind === "rateLimited") this.retryLater(tconst, outcome.retryAfterMs);
        else this.attempts.delete(tconst);
        this.store(tconst, outcome);
        return this.cached(tconst);
      })
      .catch(() => null)
      .finally(() => {
        this.inflight.delete(tconst);
        this.drain();
        this.notifyIdle();
      });
    this.inflight.set(tconst, promise);
    return promise;
  }

  private async work(): Promise<void> {
    try {
      while (this.queue.length > 0) {
        await this.backoff.wait();
        const tconst = this.queue.shift();
        if (tconst === undefined) break;
        this.queued.delete(tconst);
        await this.check(tconst);
      }
    } finally {
      this.workers--;
      this.notifyIdle();
    }
  }

  private notifyIdle(): void {
    if (this.workers > 0 || this.inflight.size > 0) return;
    for (const resolve of this.idleWaiters.splice(0)) resolve();
  }

  private needingCheck(tconsts: string[]): string[] {
    const sqlite = this.connection.sqlite();
    if (!sqlite) return [];
    const unique = [...new Set(tconsts)];
    const now = this.now();
    const fresh = new Set<string>();
    for (let start = 0; start < unique.length; start += 500) {
      const chunk = unique.slice(start, start + 500);
      const rows = sqlite
        .query<Pick<MediaRecord, "tconst" | "status" | "checked_at">, string[]>(
          `SELECT tconst, status, checked_at FROM movie_media WHERE tconst IN (${chunk.map(() => "?").join(", ")})`,
        )
        .all(...chunk);
      for (const row of rows) if (isMediaFresh(row, now)) fresh.add(row.tconst);
    }
    return unique.filter((tconst) => !fresh.has(tconst));
  }

  private record(sqlite: Database | null, tconst: string): MediaRecord | null {
    if (!sqlite) return null;
    return sqlite.query<MediaRecord, [string]>("SELECT * FROM movie_media WHERE tconst = ?").get(tconst);
  }

  private store(tconst: string, outcome: TmdbResult): MediaStatus | null {
    const sqlite = this.connection.sqlite();
    if (!sqlite) return null;
    if (outcome.kind === "rateLimited") return "error";
    const status: MediaStatus = outcome.kind;
    const movie = outcome.kind === "found" ? outcome.movie : EMPTY_MOVIE;
    try {
      sqlite.transaction(() => {
        const previous = this.record(sqlite, tconst);
        if (previous?.status === "found" && status === "error") return;
        if (!sqlite.query<{ tconst: string }, [string]>("SELECT tconst FROM movies WHERE tconst = ?").get(tconst))
          return;
        sqlite.run(UPSERT_SQL, [
          tconst,
          movie.tmdbId,
          movie.titleEn,
          movie.overview,
          movie.language,
          movie.backdropPath,
          movie.posterPath,
          status,
          this.now(),
        ]);
        const oldTitle = previous?.title_en ?? null;
        if (oldTitle === movie.titleEn) return;
        const fts = sqlite
          .query<FtsRow, [string]>(
            "SELECT r.id, m.title, m.original_title FROM movies_fts_rows r JOIN movies m ON m.tconst = r.tconst WHERE r.tconst = ?",
          )
          .get(tconst);
        if (!fts) return;
        const before = ftsTitles(fts.title, fts.original_title, oldTitle);
        const after = ftsTitles(fts.title, fts.original_title, movie.titleEn);
        if (before.titleEn === after.titleEn) return;
        sqlite.run(FTS_SQL, ["delete", fts.id, before.title, before.originalTitle, before.titleEn]);
        sqlite.run(FTS_INSERT_SQL, [fts.id, after.title, after.originalTitle, after.titleEn]);
      })();
    } catch {
      return "error";
    }
    return status;
  }
}
