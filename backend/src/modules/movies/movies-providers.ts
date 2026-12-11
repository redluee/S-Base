import { WATCH_PROVIDER_REGION } from "../../shared/movies";
import type { MovieStreaming } from "../../types/movies";
import type { MoviesMedia } from "./movies-media";
import { tmdbProviders } from "./movies-providers-tmdb";

export const PROVIDERS_TTL_MS = 24 * 60 * 60 * 1000;
export const PROVIDERS_ERROR_TTL_MS = 15 * 60 * 1000;
export const PROVIDERS_CACHE_MAX = 2000;
export const DETAIL_PROVIDERS_TIMEOUT_MS = 2000;

interface CachedProviders {
  streaming: MovieStreaming | null;
  expiresAt: number;
}

export class MoviesProviders {
  private readonly cache = new Map<number, CachedProviders>();
  private readonly inflight = new Map<number, Promise<MovieStreaming | null>>();

  constructor(
    readonly media: MoviesMedia,
    private readonly now: () => number = Date.now,
    readonly region: string = WATCH_PROVIDER_REGION,
  ) {}

  async lookup(tmdbId: number | null, timeoutMs: number = DETAIL_PROVIDERS_TIMEOUT_MS): Promise<MovieStreaming | null> {
    if (tmdbId === null || !this.media.enabled()) return null;
    const cached = this.cache.get(tmdbId);
    if (cached && cached.expiresAt > this.now()) return cached.streaming;
    if (this.media.backoff.paused()) return cached?.streaming ?? null;
    let timer: ReturnType<typeof setTimeout> | undefined;
    const timeout = new Promise<undefined>((resolve) => {
      timer = setTimeout(() => resolve(undefined), timeoutMs);
    });
    const result = await Promise.race([this.fetch(tmdbId), timeout]);
    clearTimeout(timer);
    return result === undefined ? (cached?.streaming ?? null) : result;
  }

  private fetch(tmdbId: number): Promise<MovieStreaming | null> {
    const pending = this.inflight.get(tmdbId);
    if (pending) return pending;
    const promise = tmdbProviders(this.media.fetcher, tmdbId, this.region, this.media.credentials)
      .then((outcome) => {
        if (outcome.kind === "found") {
          this.store(tmdbId, outcome.streaming, PROVIDERS_TTL_MS);
          return outcome.streaming;
        }
        if (outcome.kind === "rateLimited") this.media.backoff.pause(outcome.retryAfterMs);
        const previous = this.cache.get(tmdbId)?.streaming ?? null;
        this.store(tmdbId, previous, PROVIDERS_ERROR_TTL_MS);
        return previous;
      })
      .finally(() => this.inflight.delete(tmdbId));
    this.inflight.set(tmdbId, promise);
    return promise;
  }

  private store(tmdbId: number, streaming: MovieStreaming | null, ttl: number): void {
    this.cache.delete(tmdbId);
    this.cache.set(tmdbId, { streaming, expiresAt: this.now() + ttl });
    while (this.cache.size > PROVIDERS_CACHE_MAX) {
      const oldest = this.cache.keys().next().value;
      if (oldest === undefined) break;
      this.cache.delete(oldest);
    }
  }
}
