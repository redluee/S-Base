import { COLD_START_MIN_SIGNALS, RECOMMENDATION_GENRE_COUNT } from "../../shared/movies";
import type { MovieLibraryEntry } from "../../types/movies";
import type { FeaturedMovie, RecommendCatalog } from "./movies-recommend-catalog";
import { splitKey } from "./movies-recommend-catalog";
import { peopleNorm, relativeAffinities, signalWeight } from "./movies-scoring";

export const FILTER_GENRE_MIN_MOVIES = 50;

export interface UserProfile {
  signals: number;
  coldStart: boolean;
  people: Map<string, number>;
  genres: Map<string, number>;
  decades: Map<string, number>;
  excluded: Set<string>;
  signalGenres: string[];
  filterGenres: string[];
}

export function filterGenreMinimum(catalogSize: number): number {
  return Math.min(FILTER_GENRE_MIN_MOVIES, Math.ceil(catalogSize / 20));
}

function add(map: Map<string, number>, key: string, value: number): void {
  map.set(key, (map.get(key) ?? 0) + value);
}

export function buildProfile(entries: MovieLibraryEntry[], catalog: RecommendCatalog): UserProfile {
  const weighted = entries.map((entry) => ({ entry, weight: signalWeight(entry) })).filter((item) => item.weight !== 0);
  const signals = entries.filter(
    (entry) => entry.watchCount > 0 || entry.dismissed || entry.rating !== null || entry.favourite,
  ).length;
  const featured: Map<string, FeaturedMovie> = catalog.featured(weighted.map((item) => item.entry.tconst));
  const keys = new Set<string>();
  for (const movie of featured.values()) for (const feature of movie.features) keys.add(feature.key);
  catalog.loadPersonFrequencies(keys);

  const people = new Map<string, number>();
  const genreRaw = new Map<string, number>();
  const decadeRaw = new Map<string, number>();
  let total = 0;
  for (const { entry, weight } of weighted) {
    const movie = featured.get(entry.tconst);
    if (!movie) continue;
    total += Math.abs(weight);
    for (const feature of movie.features) {
      const [type, value] = splitKey(feature.key);
      if (type === "genre") add(genreRaw, value, weight);
      else if (type === "decade") add(decadeRaw, value, weight);
      else add(people, feature.key, weight * feature.billing * catalog.personIdf(feature.key));
    }
  }
  const norm = peopleNorm(total);
  for (const [key, value] of people) {
    if (value === 0) people.delete(key);
    else people.set(key, value / norm);
  }

  const genres = relativeAffinities(genreRaw);
  const ranked = [...genres].filter(([, value]) => value > 0);
  ranked.sort((a, b) => b[1] - a[1] || catalog.genreSize(a[0]) - catalog.genreSize(b[0]) || a[0].localeCompare(b[0]));
  const signalGenres = ranked.map(([genre]) => genre);

  return {
    signals,
    coldStart: signals < COLD_START_MIN_SIGNALS,
    people,
    genres,
    decades: relativeAffinities(decadeRaw),
    excluded: new Set(entries.map((entry) => entry.tconst)),
    signalGenres,
    filterGenres: signalGenres
      .filter((genre) => catalog.genreSize(genre) >= filterGenreMinimum(catalog.size))
      .slice(0, RECOMMENDATION_GENRE_COUNT),
  };
}

export function topPeople(profile: UserProfile, limit: number): string[] {
  const people = [...profile.people].filter(([, value]) => value > 0);
  people.sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0]));
  return [...new Set(people.map(([key]) => splitKey(key)[1]))].slice(0, limit);
}
