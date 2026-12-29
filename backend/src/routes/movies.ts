import { Elysia, t } from "elysia";
import { movies, moviesAuth } from "../context";
import { checkGenre } from "../modules/movies/movies-library-rules";
import {
  ONBOARDING_LIMIT_MAX,
  RECOMMENDATION_DEPTH,
  RECOMMENDATION_LIMIT_MAX,
  SEARCH_LIMIT_MAX,
  SEARCH_OFFSET_MAX,
  SEARCH_QUERY_MAX,
  STATS_PERIODS,
  WATCHED_PAGE_SIZE_MAX,
  WATCHLIST_SORTS,
} from "../shared/movies";
import { literals } from "../utils/schema";

const tconstParams = t.Object({ tconst: t.String({ pattern: "^tt\\d{7,9}$" }) });
const watchParams = t.Object({ id: t.Numeric({ minimum: 1 }) });
const rating = t.Nullable(t.Number());
const note = t.Nullable(t.String({ maxLength: 5000 }));
const watchedOn = t.Nullable(t.String({ maxLength: 10 }));

export const movieRoutes = new Elysia().group("/api/movies", (app) =>
  app
    .use(moviesAuth)
    .get("/status", ({ userId }) => movies.catalog.status(userId))
    .get("/search", ({ userId, query }) => movies.catalog.search(userId, query.q, query.limit, query.offset), {
      query: t.Object({
        q: t.String({ minLength: 1, maxLength: SEARCH_QUERY_MAX }),
        limit: t.Optional(t.Numeric({ minimum: 1, maximum: SEARCH_LIMIT_MAX })),
        offset: t.Optional(t.Numeric({ minimum: 0, maximum: SEARCH_OFFSET_MAX })),
      }),
    })
    .get("/movie/:tconst", ({ userId, params }) => movies.catalog.detail(userId, params.tconst), {
      params: tconstParams,
    })
    .get(
      "/recommendations",
      ({ userId, query }) =>
        movies.recommend.recommendations(userId, {
          genre: checkGenre(query.genre),
          limit: query.limit,
          offset: query.offset,
          listId: query.listId,
        }),
      {
        query: t.Object({
          genre: t.Optional(t.String({ minLength: 1, maxLength: 60 })),
          limit: t.Optional(t.Numeric({ minimum: 1, maximum: RECOMMENDATION_LIMIT_MAX })),
          offset: t.Optional(t.Numeric({ minimum: 0, maximum: RECOMMENDATION_DEPTH })),
          listId: t.Optional(t.String({ minLength: 1, maxLength: 40 })),
        }),
      },
    )
    .get("/onboarding", ({ userId, query }) => movies.recommend.onboarding(userId, query.limit), {
      query: t.Object({ limit: t.Optional(t.Numeric({ minimum: 1, maximum: ONBOARDING_LIMIT_MAX })) }),
    })
    .get("/watchlist", ({ userId, query }) => movies.library.watchlist(userId, query.sort ?? "added"), {
      query: t.Object({ sort: t.Optional(literals(WATCHLIST_SORTS)) }),
    })
    .get("/watched", ({ userId, query }) => movies.library.watched(userId, query), {
      query: t.Object({
        limit: t.Optional(t.Numeric({ minimum: 1, maximum: WATCHED_PAGE_SIZE_MAX })),
        offset: t.Optional(t.Numeric({ minimum: 0 })),
      }),
    })
    .get("/stats", ({ userId, query }) => movies.library.stats(userId, query.period ?? "all"), {
      query: t.Object({ period: t.Optional(literals(STATS_PERIODS)) }),
    })
    .get("/hidden", ({ userId }) => movies.library.hidden(userId))
    .get("/favourites", ({ userId }) => movies.library.favourites(userId))
    .put(
      "/movie/:tconst/entry",
      ({ userId, params, body }) => movies.library.updateEntry(userId, params.tconst, body),
      {
        params: tconstParams,
        body: t.Object({ rating: t.Optional(rating), onWatchlist: t.Optional(t.Boolean()) }),
      },
    )
    .post(
      "/movie/:tconst/watches",
      ({ userId, params, body }) => movies.library.addWatch(userId, params.tconst, body),
      {
        params: tconstParams,
        body: t.Object({
          watchedOn,
          note: t.Optional(note),
          rating: t.Optional(rating),
          favourite: t.Optional(t.Boolean()),
        }),
      },
    )
    .patch("/watches/:id", ({ userId, params, body }) => movies.library.updateWatch(userId, params.id, body), {
      params: watchParams,
      body: t.Object({ watchedOn: t.Optional(watchedOn), note: t.Optional(note) }),
    })
    .delete("/watches/:id", ({ userId, params }) => ({ entry: movies.library.removeWatch(userId, params.id) }), {
      params: watchParams,
    })
    .put("/movie/:tconst/dismiss", ({ userId, params }) => movies.library.dismiss(userId, params.tconst), {
      params: tconstParams,
    })
    .delete(
      "/movie/:tconst/dismiss",
      ({ userId, params }) => ({ entry: movies.library.undismiss(userId, params.tconst) }),
      {
        params: tconstParams,
      },
    )
    .put("/movie/:tconst/favourite", ({ userId, params }) => movies.library.favourite(userId, params.tconst), {
      params: tconstParams,
    })
    .delete(
      "/movie/:tconst/favourite",
      ({ userId, params }) => ({ entry: movies.library.unfavourite(userId, params.tconst) }),
      { params: tconstParams },
    ),
);
