import type { Database } from "bun:sqlite";
import { movieDecade, ONBOARDING_MIN_VOTES, RECOMMENDATION_DEPTH, RECOMMENDATION_LIMIT } from "../../shared/movies";
import type {
  MovieMatch,
  MovieRecommendationQuery,
  MovieRecommendations,
  MovieSummary,
  Recommendation,
} from "../../types/movies";
import { AppError } from "../../utils/errors";
import type { CatalogConnection } from "./catalog-db";
import type { MoviesLibrary } from "./movies-library";
import type { MoviesMedia } from "./movies-media";
import { type FeaturedMovie, RecommendCatalog } from "./movies-recommend-catalog";
import { buildProfile, topPeople, type UserProfile } from "./movies-recommend-profile";
import {
  bayesianRating,
  calibrateMatchK,
  coldStartPercent,
  coldStartScore,
  diversify,
  genreFit,
  matchPercent,
  peopleScore,
  qualityScore,
  recommendationScore,
  sameFranchise,
  similarityScore,
} from "./movies-scoring";

export const CANDIDATE_PEOPLE = 60;
export const CANDIDATE_GENRES = 3;
export const CANDIDATE_BAYES = 300;
export const COLD_START_POOL = 200;
export const ONBOARDING_LIMIT = 20;
export const ONBOARDING_POOL_FACTOR = 8;
export const RANKED_CACHE_MAX = 10;
export const LIST_SNAPSHOT_MAX = 8;
export const MIN_RUNTIME = 60;
export const DOCUMENTARY = "Documentary";

interface Scored {
  movie: FeaturedMovie;
  sim: number;
  bayes: number;
  quality: number;
  score: number;
}

interface RankedEntry {
  item: Scored;
  percent: number;
}

interface RankedList {
  coldStart: boolean;
  entries: RankedEntry[];
}

interface ListSnapshot extends RankedList {
  listId: string;
}

interface ProfileState {
  version: number;
  catalog: RecommendCatalog;
  profile: UserProfile;
  ranked: Map<string, Scored[]>;
  k: number | null;
}

interface Context {
  catalog: RecommendCatalog;
  state: ProfileState;
}

function byScore(a: Scored, b: Scored): number {
  return b.score - a.score || b.movie.imdbVotes - a.movie.imdbVotes || a.movie.tconst.localeCompare(b.movie.tconst);
}

function eligible(profile: UserProfile, movie: FeaturedMovie): boolean {
  if (movie.runtime !== null && movie.runtime < MIN_RUNTIME) return false;
  return !movie.genres.includes(DOCUMENTARY) || (profile.genres.get(DOCUMENTARY) ?? 0) > 0;
}

function credits(item: Scored) {
  return item.movie;
}

function remember<T>(cache: Map<string, T>, key: string, value: T): void {
  if (cache.size >= RANKED_CACHE_MAX) {
    const oldest = [...cache.keys()].find((cachedKey) => cachedKey !== "");
    if (oldest !== undefined) cache.delete(oldest);
  }
  cache.set(key, value);
}

export class MoviesRecommend {
  private catalogState: { sqlite: Database; catalog: RecommendCatalog } | null = null;
  private readonly profiles = new Map<number, ProfileState>();
  private readonly snapshots = new Map<number, Map<string, ListSnapshot>>();

  constructor(
    readonly connection: CatalogConnection,
    readonly library: MoviesLibrary,
    readonly media: MoviesMedia,
  ) {}

  recommendations(userId: number, query: MovieRecommendationQuery): MovieRecommendations {
    const context = this.requireContext(userId);
    const limit = query.limit ?? RECOMMENDATION_LIMIT;
    const offset = query.offset ?? 0;
    const list = this.list(userId, context, query.genre ?? null, query.listId);
    const start = 1 + offset;
    const top = offset === 0 ? (list.entries[0] ?? null) : null;
    const items = list.entries.slice(start, start + limit);
    return {
      ...this.build(top, items, list.coldStart, context.state.profile.filterGenres),
      hasMore: start + limit < list.entries.length,
      listId: list.listId,
    };
  }

  onboarding(userId: number, limit = ONBOARDING_LIMIT): MovieSummary[] {
    this.connection.require();
    const catalog = this.catalog();
    if (!catalog) return [];
    const skip = new Set(
      this.library
        .entries(userId)
        .filter((entry) => entry.watchCount > 0 || entry.dismissed || entry.rating !== null)
        .map((entry) => entry.tconst),
    );
    const pool = catalog
      .popular(ONBOARDING_MIN_VOTES, limit * ONBOARDING_POOL_FACTOR + skip.size)
      .filter((movie) => !skip.has(movie.tconst));
    const decades = new Map<number, string[]>();
    for (const movie of pool) {
      const decade = movieDecade(movie.year);
      const list = decades.get(decade);
      if (list) list.push(movie.tconst);
      else decades.set(decade, [movie.tconst]);
    }
    const queues = [...decades.entries()].sort((a, b) => b[0] - a[0]).map(([, list]) => list);
    const people = catalog.featured(pool.map((movie) => movie.tconst));
    const picked: string[] = [];
    const pickedCredits: FeaturedMovie[] = [];
    for (let round = 0; picked.length < limit && queues.some((queue) => queue.length > round); round++) {
      for (const queue of queues) {
        if (picked.length >= limit) break;
        if (queue.length <= round) continue;
        const movie = people.get(queue[round]);
        if (movie && pickedCredits.some((other) => sameFranchise(movie, other))) continue;
        if (movie) pickedCredits.push(movie);
        picked.push(queue[round]);
      }
    }
    const summaries = this.connection.summaries(picked);
    const result = picked.flatMap((tconst) => summaries.get(tconst) ?? []);
    this.queueMedia(result);
    return result;
  }

  matchFor(userId: number, tconst: string): MovieMatch | null {
    const context = this.context(userId);
    if (!context || context.state.profile.coldStart) return null;
    const movie = context.catalog.featured([tconst]).get(tconst);
    if (!movie) return null;
    return { percent: matchPercent(this.score(context, movie).score, this.matchK(context)) };
  }

  matchMany(userId: number, tconsts: string[]): Map<string, number> {
    const result = new Map<string, number>();
    const context = this.context(userId);
    if (!context || context.state.profile.coldStart || tconsts.length === 0) return result;
    const k = this.matchK(context);
    for (const movie of context.catalog.featured(new Set(tconsts)).values()) {
      result.set(movie.tconst, matchPercent(this.score(context, movie).score, k));
    }
    return result;
  }

  private catalog(): RecommendCatalog | null {
    const sqlite = this.connection.sqlite();
    if (!sqlite) {
      this.catalogState = null;
      this.profiles.clear();
      this.snapshots.clear();
      return null;
    }
    if (this.catalogState?.sqlite !== sqlite) {
      this.catalogState = { sqlite, catalog: new RecommendCatalog(sqlite) };
      this.profiles.clear();
      this.snapshots.clear();
    }
    return this.catalogState.catalog;
  }

  private requireContext(userId: number): Context {
    this.connection.require();
    const context = this.context(userId);
    if (!context) throw new AppError(503, "movies.catalogMissing");
    return context;
  }

  private context(userId: number): Context | null {
    const catalog = this.catalog();
    if (!catalog) return null;
    const version = this.library.libraryVersion(userId);
    let state = this.profiles.get(userId);
    if (!state || state.version !== version || state.catalog !== catalog) {
      state = {
        version,
        catalog,
        profile: buildProfile(this.library.entries(userId), catalog),
        ranked: new Map(),
        k: null,
      };
      this.profiles.set(userId, state);
    }
    return { catalog, state };
  }

  private score(context: Context, movie: FeaturedMovie): Scored {
    const { profile } = context.state;
    const bayes =
      movie.imdbRating === null
        ? context.catalog.mean
        : bayesianRating(movie.imdbRating, movie.imdbVotes, context.catalog.mean);
    const quality = qualityScore(bayes, context.catalog.mean);
    const genre = genreFit(profile.genres, movie.genres);
    const parts = {
      people: peopleScore(profile.people, movie.features),
      genreFit: genre.fit,
      genreDamping: genre.damping,
      decadeFit: profile.decades.get(String(movieDecade(movie.year))) ?? 0,
      quality,
    };
    return { movie, sim: similarityScore(parts), bayes, quality, score: recommendationScore(parts) };
  }

  private ranked(context: Context, genre: string | null): Scored[] {
    const key = genre ?? "";
    const { catalog, state } = context;
    const cached = state.ranked.get(key);
    if (cached) return cached;
    const { profile } = state;
    const ids = new Set([
      ...catalog.moviesWithPeople(topPeople(profile, CANDIDATE_PEOPLE)),
      ...catalog.topBayesian(profile.signalGenres.slice(0, CANDIDATE_GENRES), CANDIDATE_BAYES),
      ...(genre ? catalog.topBayesian([genre], CANDIDATE_BAYES) : []),
    ]);
    for (const tconst of profile.excluded) ids.delete(tconst);
    const ranked = [...catalog.featured(ids).values()]
      .filter((movie) => eligible(profile, movie))
      .map((movie) => this.score(context, movie))
      .filter((item) => item.sim > 0)
      .sort(byScore);
    remember(state.ranked, key, ranked);
    return ranked;
  }

  private matchK(context: Context): number {
    const { state } = context;
    if (state.k === null) state.k = calibrateMatchK(this.ranked(context, null)[0]?.score ?? 0);
    return state.k;
  }

  private list(userId: number, context: Context, genre: string | null, listId?: string): ListSnapshot {
    const snapshots = this.snapshots.get(userId) ?? new Map<string, ListSnapshot>();
    this.snapshots.set(userId, snapshots);
    const genreKey = genre ?? "";
    const requested = listId === undefined ? undefined : snapshots.get(`${listId}|${genreKey}`);
    if (requested) return requested;
    const key = `${context.state.version}|${genreKey}`;
    const cached = snapshots.get(key);
    if (cached) return cached;
    const list = { ...this.rankList(context, genre), listId: String(context.state.version) };
    if (snapshots.size >= LIST_SNAPSHOT_MAX) {
      const oldest = snapshots.keys().next().value;
      if (oldest !== undefined) snapshots.delete(oldest);
    }
    snapshots.set(key, list);
    return list;
  }

  private rankList(context: Context, genre: string | null): RankedList {
    const { profile } = context.state;
    if (profile.coldStart) return this.coldStart(context, genre, true);
    const base = this.ranked(context, null);
    if (base.length === 0) return this.coldStart(context, genre, false);
    const top = base[0];
    const pool = genre
      ? this.ranked(context, genre).filter(
          (item) => item.movie.tconst !== top.movie.tconst && item.movie.genres.includes(genre),
        )
      : base.slice(1);
    const ordered = diversify([top, ...pool], credits, RECOMMENDATION_DEPTH + 1, RECOMMENDATION_DEPTH + 1);
    const k = this.matchK(context);
    return { coldStart: false, entries: ordered.map((item) => ({ item, percent: matchPercent(item.score, k) })) };
  }

  private coldStart(context: Context, genre: string | null, coldStart: boolean): RankedList {
    const { catalog, state } = context;
    const { profile } = state;
    const liked = new Set(profile.signalGenres);
    const rank = (genres: string[]) => {
      const ids = catalog.topBayesian(genres, COLD_START_POOL).filter((tconst) => !profile.excluded.has(tconst));
      return [...catalog.featured(ids).values()]
        .filter((movie) => eligible(profile, movie))
        .map((movie) => {
          const item = this.score(context, movie);
          const matching = movie.genres.filter((name) => liked.has(name)).length;
          return { ...item, score: coldStartScore(matching, item.quality) };
        })
        .sort((a, b) => b.score - a.score || b.bayes - a.bayes || byScore(a, b));
    };
    const base = rank(profile.signalGenres.slice(0, 1));
    const top = base[0];
    const pool = (genre ? rank([genre]) : base).filter((item) => item.movie.tconst !== top?.movie.tconst);
    const ordered = top ? diversify([top, ...pool], credits, RECOMMENDATION_DEPTH + 1, RECOMMENDATION_DEPTH + 1) : [];
    return {
      coldStart,
      entries: ordered.map((item, index) => ({ item, percent: coldStartPercent(index, ordered.length) })),
    };
  }

  private build(
    top: RankedEntry | null,
    items: RankedEntry[],
    coldStart: boolean,
    genres: string[],
  ): Omit<MovieRecommendations, "hasMore" | "listId"> {
    const shown = top ? [top, ...items] : items;
    const summaries = this.connection.summaries(shown.map((entry) => entry.item.movie.tconst));
    const toRecommendation = (entry: RankedEntry): Recommendation[] => {
      const movie = summaries.get(entry.item.movie.tconst);
      return movie ? [{ movie, match: { percent: entry.percent } }] : [];
    };
    const list = items.flatMap(toRecommendation);
    const [first] = top ? toRecommendation(top) : [];
    this.queueMedia([...(first ? [first.movie] : []), ...list.map((item) => item.movie)]);
    const hero = first
      ? { ...first, movie: { ...first.movie, overview: this.media.cached(first.movie.tconst)?.overview ?? null } }
      : null;
    return { coldStart, top: hero, items: list, genres };
  }

  private queueMedia(movies: MovieSummary[]): void {
    const missing = movies.filter((movie) => !movie.backdropPath && !movie.posterPath).map((movie) => movie.tconst);
    if (missing.length > 0) this.media.queueMissing(missing);
  }
}
