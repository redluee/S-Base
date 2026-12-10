import type { TmdbResult } from "./movies-media-tmdb";

const sleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms));

export class TmdbBackoff {
  private pausedUntil = 0;

  until(): number {
    return this.pausedUntil;
  }

  paused(): boolean {
    return this.pausedUntil > Date.now();
  }

  pause(ms: number): void {
    this.pausedUntil = Math.max(this.pausedUntil, Date.now() + ms);
  }

  async wait(): Promise<void> {
    while (true) {
      const wait = this.pausedUntil - Date.now();
      if (wait <= 0) return;
      await sleep(wait);
    }
  }
}

export interface BulkLookupOptions {
  concurrency: number;
  requestsPerSecond: number;
  maxAttempts: number;
  onOutcome: (tconst: string, outcome: TmdbResult) => void;
  backoff?: TmdbBackoff;
}

export async function runBulkLookups(
  tconsts: string[],
  lookup: (tconst: string) => Promise<TmdbResult>,
  options: BulkLookupOptions,
): Promise<void> {
  const spacing = 1000 / options.requestsPerSecond;
  const backoff = options.backoff ?? new TmdbBackoff();
  let nextSlot = 0;
  let index = 0;
  const throttle = async () => {
    while (true) {
      const wait = Math.max(backoff.until(), nextSlot) - Date.now();
      if (wait <= 0) break;
      await sleep(wait);
    }
    nextSlot = Math.max(Date.now(), nextSlot) + spacing;
  };
  const worker = async () => {
    while (index < tconsts.length) {
      const tconst = tconsts[index++];
      let outcome: TmdbResult = { kind: "error" };
      for (let attempt = 0; attempt < options.maxAttempts; attempt++) {
        await throttle();
        outcome = await lookup(tconst);
        if (outcome.kind !== "rateLimited") break;
        backoff.pause(outcome.retryAfterMs);
      }
      options.onOutcome(tconst, outcome);
    }
  };
  const concurrency = Math.max(1, Math.min(options.concurrency, tconsts.length));
  await Promise.all(Array.from({ length: concurrency }, worker));
}
