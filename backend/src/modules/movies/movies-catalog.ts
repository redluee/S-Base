import { and, asc, eq } from "drizzle-orm";
import type { MovieDetail, MovieSearchPage, MovieStatus } from "../../types/movies";
import { NotFoundError } from "../../utils/errors";
import type { CatalogConnection } from "./catalog-db";
import { catalogMedia, catalogMoviePeople, catalogPeople } from "./catalog-schema";
import type { MoviesLibrary } from "./movies-library";
import type { MoviesMedia } from "./movies-media";
import type { MoviesProviders } from "./movies-providers";
import type { MoviesRecommend } from "./movies-recommend";
import { SEARCH_OFFSET_MAX } from "../../shared/movies";

export const SEARCH_LIMIT_DEFAULT = 12;
export const DETAIL_CAST_LIMIT = 6;
const SEARCH_TOKEN_LIMIT = 8;
export const SEARCH_VOTES_WEIGHT = 2;

export function ftsPrefixQuery(q: string): string | null {
  const tokens = q.normalize("NFKC").match(/[\p{L}\p{N}]+/gu) ?? [];
  if (tokens.length === 0) return null;
  return tokens
    .slice(0, SEARCH_TOKEN_LIMIT)
    .map((token) => `"${token}"*`)
    .join(" ");
}

export class MoviesCatalog {
  constructor(
    readonly connection: CatalogConnection,
    readonly media: MoviesMedia,
    readonly library: MoviesLibrary,
    readonly recommend: MoviesRecommend,
    readonly providers: MoviesProviders,
  ) {}

  status(userId: number): MovieStatus {
    return { catalog: this.connection.info(), tmdb: this.media.enabled(), counts: this.library.counts(userId) };
  }

  search(userId: number, q: string, limit: number = SEARCH_LIMIT_DEFAULT, offset = 0): MovieSearchPage {
    this.connection.require();
    const sqlite = this.connection.sqlite();
    const match = ftsPrefixQuery(q);
    if (!sqlite || !match) return { items: [], hasMore: false };
    const found = sqlite
      .query<{ tconst: string }, [string, number, number, number]>(
        `SELECT r.tconst FROM movies_fts
         JOIN movies_fts_rows r ON r.id = movies_fts.rowid
         JOIN movies m ON m.tconst = r.tconst
         WHERE movies_fts MATCH ?
         ORDER BY bm25(movies_fts) - ? * log10(m.imdb_votes + 1), m.imdb_votes DESC, m.tconst
         LIMIT ? OFFSET ?`,
      )
      .all(match, SEARCH_VOTES_WEIGHT, limit + 1, offset)
      .map((row) => row.tconst);
    const tconsts = found.slice(0, limit);
    const summaries = this.connection.summaries(tconsts);
    const entries = new Map(this.library.entries(userId).map((entry) => [entry.tconst, entry]));
    this.media.queueMissing(tconsts);
    const items = tconsts.flatMap((tconst) => {
      const summary = summaries.get(tconst);
      if (!summary) return [];
      const entry = entries.get(tconst);
      return [
        {
          ...summary,
          watched: (entry?.watchCount ?? 0) > 0,
          onWatchlist: entry?.onWatchlist ?? false,
          favourite: entry?.favourite ?? false,
        },
      ];
    });
    return { items, hasMore: found.length > limit && offset + limit <= SEARCH_OFFSET_MAX };
  }

  async detail(userId: number, tconst: string): Promise<MovieDetail> {
    this.connection.require();
    if (!this.connection.summaries([tconst]).has(tconst)) throw new NotFoundError("movies.notFound");
    const found = await this.media.lookup(tconst);
    const streaming = await this.providers.lookup(found?.tmdbId ?? null);
    const db = this.connection.require();
    const summary = this.connection.summaries([tconst]).get(tconst);
    if (!summary) throw new NotFoundError("movies.notFound");
    const media = db
      .select({ overview: catalogMedia.overview, language: catalogMedia.language })
      .from(catalogMedia)
      .where(eq(catalogMedia.tconst, tconst))
      .get();
    const credits = (role: "writer" | "actor") =>
      db
        .select({ name: catalogPeople.name })
        .from(catalogMoviePeople)
        .innerJoin(catalogPeople, eq(catalogPeople.nconst, catalogMoviePeople.nconst))
        .where(and(eq(catalogMoviePeople.tconst, tconst), eq(catalogMoviePeople.role, role)))
        .orderBy(asc(catalogMoviePeople.ordering))
        .all()
        .map((row) => row.name);
    return {
      ...summary,
      overview: media?.overview ?? null,
      language: media?.language ?? null,
      writers: credits("writer"),
      cast: credits("actor").slice(0, DETAIL_CAST_LIMIT),
      entry: this.library.entryState(userId, tconst),
      match: this.recommend.matchFor(userId, tconst),
      streaming,
    };
  }
}
