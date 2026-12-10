import { eq } from "drizzle-orm";
import { movies } from "../../context";
import db from "../../db/client";
import { movieEntries, movieWatches } from "../../db/schema";
import type { TestCatalogMovie } from "./test-catalog";

const GENRE_POOL = ["Comedy", "Action", "Thriller", "Horror", "Sci-Fi", "Romance", "Crime", "Animation", "Drama"];

function filler(index: number): TestCatalogMovie {
  return {
    tconst: `tt09${String(index).padStart(5, "0")}`,
    title: `Filler ${index}`,
    year: 1960 + ((index * 7) % 60),
    imdbRating: 5.5 + (index % 30) / 10,
    imdbVotes: 6_000 + index * 1_500,
    genres: [...new Set([GENRE_POOL[index % GENRE_POOL.length], GENRE_POOL[(index * 5 + 2) % GENRE_POOL.length]])],
    directors: [`Filler Director ${index}`],
    cast: [`Filler Actor ${index}`, `Filler Actor ${index + 1}`],
  };
}

export const RECOMMEND_FIXTURE: TestCatalogMovie[] = [
  {
    tconst: "tt0000101",
    title: "Arrival",
    year: 2016,
    imdbRating: 7.9,
    imdbVotes: 800_000,
    genres: ["Drama", "Sci-Fi"],
    directors: ["Denis V"],
    cast: ["Amy A", "Jeremy R"],
  },
  {
    tconst: "tt0000102",
    title: "Sicario",
    year: 2015,
    imdbRating: 7.6,
    imdbVotes: 500_000,
    genres: ["Crime", "Thriller"],
    directors: ["Denis V"],
    cast: ["Emily B"],
  },
  {
    tconst: "tt0000103",
    title: "Prisoners",
    year: 2013,
    imdbRating: 8.1,
    imdbVotes: 700_000,
    genres: ["Crime", "Drama"],
    directors: ["Denis V"],
    cast: ["Hugh J"],
  },
  {
    tconst: "tt0000104",
    title: "Enemy",
    year: 2013,
    imdbRating: 6.9,
    imdbVotes: 200_000,
    genres: ["Mystery", "Thriller"],
    directors: ["Denis V"],
    cast: ["Jake G"],
  },
  {
    tconst: "tt0000105",
    title: "Incendies",
    year: 2010,
    imdbRating: 8.3,
    imdbVotes: 180_000,
    genres: ["Drama", "Mystery"],
    directors: ["Denis V"],
    cast: ["Lubna A"],
  },
  {
    tconst: "tt0000201",
    title: "Past Lives",
    year: 2023,
    imdbRating: 7.8,
    imdbVotes: 120_000,
    genres: ["Drama", "Romance"],
    directors: ["Celine S"],
    cast: ["Greta L", "Teo Y"],
  },
  {
    tconst: "tt0000202",
    title: "Aftersun",
    year: 2022,
    imdbRating: 7.6,
    imdbVotes: 110_000,
    genres: ["Drama"],
    directors: ["Charlotte W"],
    cast: ["Paul M", "Greta L"],
  },
  {
    tconst: "tt0000203",
    title: "Perfect Days",
    year: 2023,
    imdbRating: 7.9,
    imdbVotes: 60_000,
    genres: ["Drama", "Romance"],
    directors: ["Wim W"],
    cast: ["Greta L", "Paul M"],
  },
  {
    tconst: "tt0000301",
    title: "Midsommar",
    year: 2019,
    imdbRating: 7.1,
    imdbVotes: 400_000,
    genres: ["Horror", "Mystery"],
    directors: ["Ari A"],
    cast: ["Florence P", "Jack R"],
  },
  {
    tconst: "tt0000302",
    title: "Little Women",
    year: 2019,
    imdbRating: 7.8,
    imdbVotes: 250_000,
    genres: ["Romance"],
    directors: ["Greta G"],
    cast: ["Saoirse R", "Florence P"],
  },
  {
    tconst: "tt0000401",
    title: "Meh One",
    year: 2015,
    imdbRating: 5.5,
    imdbVotes: 40_000,
    genres: ["Drama", "Sci-Fi"],
    directors: ["Meh Director"],
    cast: ["Meh Actor"],
  },
  {
    tconst: "tt0000402",
    title: "Meh Two",
    year: 2016,
    imdbRating: 8.4,
    imdbVotes: 90_000,
    genres: ["Drama", "Sci-Fi"],
    directors: ["Meh Director"],
    cast: ["Meh Actor"],
  },
  {
    tconst: "tt0000501",
    title: "Boring One",
    year: 2001,
    imdbRating: 5.0,
    imdbVotes: 20_000,
    genres: ["Western"],
    directors: ["Boring Director"],
    cast: ["Boring Actor"],
  },
  {
    tconst: "tt0000502",
    title: "Boring Two",
    year: 2003,
    imdbRating: 8.0,
    imdbVotes: 30_000,
    genres: ["Western"],
    directors: ["Boring Director"],
    cast: ["Boring Actor"],
  },
  {
    tconst: "tt0000601",
    title: "Saved For Later",
    year: 2018,
    imdbRating: 7.4,
    imdbVotes: 70_000,
    genres: ["Drama", "Sci-Fi"],
    directors: ["Denis V"],
    cast: ["Amy A"],
  },
  {
    tconst: "tt0000701",
    title: "Classic",
    year: 1957,
    imdbRating: 9.0,
    imdbVotes: 900_000,
    genres: ["Crime", "Drama"],
    directors: ["Sidney L"],
    cast: ["Henry F"],
  },
  {
    tconst: "tt0000702",
    title: "Eighties Hit",
    year: 1985,
    imdbRating: 8.5,
    imdbVotes: 1_200_000,
    genres: ["Adventure", "Comedy"],
    directors: ["Robert Z"],
    cast: ["Michael F"],
  },
  {
    tconst: "tt0000703",
    title: "Nineties Hit",
    year: 1994,
    imdbRating: 8.8,
    imdbVotes: 2_000_000,
    genres: ["Crime"],
    directors: ["Quentin T"],
    cast: ["John T"],
  },
  {
    tconst: "tt0000704",
    title: "Small Indie",
    year: 2012,
    imdbRating: 9.5,
    imdbVotes: 7_000,
    genres: ["Drama"],
    directors: ["Indie D"],
    cast: ["Indie A"],
  },
  {
    tconst: "tt0000106",
    title: "Denis Doc",
    year: 2017,
    runtime: 95,
    imdbRating: 7.8,
    imdbVotes: 60_000,
    genres: ["Documentary"],
    directors: ["Denis V"],
    cast: ["Denis Narrator"],
  },
  {
    tconst: "tt0000107",
    title: "Denis Short",
    year: 2011,
    runtime: 40,
    imdbRating: 8.0,
    imdbVotes: 60_000,
    genres: ["Drama"],
    directors: ["Denis V"],
    cast: ["Short Actor"],
  },
  {
    tconst: "tt0000108",
    title: "Nature Doc",
    year: 2019,
    runtime: 88,
    imdbRating: 7.5,
    imdbVotes: 30_000,
    genres: ["Documentary"],
    directors: ["Doc D"],
    cast: ["Doc Narrator"],
  },
  {
    tconst: "tt0000801",
    title: "Saga One",
    year: 2001,
    imdbRating: 7.1,
    imdbVotes: 40_000,
    genres: ["Action", "Adventure"],
    directors: ["Saga D1"],
    writers: ["Saga W1", "Saga W2"],
    cast: ["Saga Hero 1"],
  },
  {
    tconst: "tt0000802",
    title: "Saga Two",
    year: 2002,
    imdbRating: 7.2,
    imdbVotes: 40_000,
    genres: ["Action", "Adventure"],
    directors: ["Saga D2"],
    writers: ["Saga W1", "Saga W2"],
    cast: ["Saga Hero 2"],
  },
  {
    tconst: "tt0000803",
    title: "Saga Three",
    year: 2003,
    imdbRating: 7.3,
    imdbVotes: 40_000,
    genres: ["Action", "Adventure"],
    directors: ["Saga D3"],
    writers: ["Saga W1", "Saga W2"],
    cast: ["Saga Hero 3"],
  },
  {
    tconst: "tt0000804",
    title: "Saga Four",
    year: 2004,
    imdbRating: 7.4,
    imdbVotes: 40_000,
    genres: ["Action", "Adventure"],
    directors: ["Saga D4"],
    writers: ["Saga W1", "Saga W2"],
    cast: ["Saga Hero 4"],
  },
  {
    tconst: "tt0000805",
    title: "Epic One",
    year: 2005,
    imdbRating: 7.1,
    imdbVotes: 300_000,
    genres: ["Adventure"],
    directors: ["Epic D"],
    writers: ["Epic W"],
    cast: ["Epic Hero"],
  },
  {
    tconst: "tt0000806",
    title: "Epic Two",
    year: 2015,
    imdbRating: 7.1,
    imdbVotes: 280_000,
    genres: ["Adventure"],
    directors: ["Epic D"],
    writers: ["Epic W"],
    cast: ["Epic Sidekick"],
  },
  ...Array.from({ length: 40 }, (_, index) => filler(index + 1)),
];

export interface FixtureEntry {
  tconst: string;
  rating?: number | null;
  watches?: number;
  onWatchlist?: boolean;
  dismissed?: boolean;
  favourite?: boolean;
}

export function seedEntries(userId: number, entries: FixtureEntry[]): void {
  const now = Date.now();
  for (const entry of entries) {
    const row = db
      .insert(movieEntries)
      .values({
        userId,
        tconst: entry.tconst,
        title: RECOMMEND_FIXTURE.find((movie) => movie.tconst === entry.tconst)?.title ?? entry.tconst,
        rating: entry.rating ?? null,
        onWatchlist: entry.onWatchlist ?? false,
        watchlistAddedAt: entry.onWatchlist ? now : null,
        dismissedAt: entry.dismissed ? now : null,
        favouriteAt: entry.favourite ? now : null,
        createdAt: now,
        updatedAt: now,
      })
      .returning()
      .get();
    for (let index = 0; index < (entry.watches ?? 0); index++) {
      db.insert(movieWatches).values({ entryId: row.id, watchedOn: null, createdAt: now }).run();
    }
  }
  movies.library.bumpLibraryVersion(userId);
}

export function clearEntries(userId?: number): void {
  if (userId === undefined) db.delete(movieEntries).run();
  else db.delete(movieEntries).where(eq(movieEntries.userId, userId)).run();
  if (userId !== undefined) movies.library.bumpLibraryVersion(userId);
}

export const LIKED_PROFILE: FixtureEntry[] = [
  { tconst: "tt0000101", rating: 5, watches: 1 },
  { tconst: "tt0000201", rating: 5, watches: 1 },
  { tconst: "tt0000202", rating: 5, watches: 2 },
  { tconst: "tt0000301", watches: 1 },
  { tconst: "tt0000401", rating: 1, watches: 1 },
  { tconst: "tt0000501", dismissed: true },
  { tconst: "tt0000601", onWatchlist: true },
];
