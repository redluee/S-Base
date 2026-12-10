import { MATCH_PERCENT_MAX, MATCH_PERCENT_MIN, type MovieFeatureType, type MoviePersonRole } from "../../shared/movies";

export const BAYES_PRIOR_VOTES = 25_000;
export const NEUTRAL_RATING = 3;
export const UNRATED_WATCH_WEIGHT = 0.3;
export const REWATCH_WEIGHT = 0.15;
export const REWATCH_WEIGHT_MAX = 0.45;
export const DISMISSED_WEIGHT = -0.3;
export const WATCHLIST_WEIGHT = 0.15;
export const FAVOURITE_BONUS = 0.25;
export const BILLING_STEP = 0.25;

export const PERSON_WEIGHTS: Record<MoviePersonRole, number> = { director: 1.75, writer: 0.75, actor: 1 };
export const WRITER_MAX_ORDERING = 2;
export const PEOPLE_SCALE = 2;
export const PEOPLE_NORM_SIGNALS = 10;
export const PEOPLE_SCORE_WEIGHT = 1;
export const GENRE_SCORE_WEIGHT = 0.5;
export const DECADE_SCORE_WEIGHT = 0.1;
export const QUALITY_SCORE_WEIGHT = 0.6;
export const GENRE_DAMPING_MIN = 0.35;

export const DIRECTOR_CAP = 2;
export const FRANCHISE_CAP = 2;
export const DIVERSITY_WINDOW = 30;
export const FRANCHISE_MIN_WRITERS = 2;

export interface ScoringEntry {
  rating: number | null;
  watchCount: number;
  onWatchlist: boolean;
  dismissed: boolean;
  favourite: boolean;
}

export interface MovieFeature {
  key: string;
  type: MovieFeatureType;
  billing: number;
}

export interface ScoreParts {
  people: number;
  genreFit: number;
  genreDamping: number;
  decadeFit: number;
  quality: number;
}

export interface Credits {
  directors: string[];
  writers: string[];
}

function clamp(value: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, value));
}

function baseWeight(entry: ScoringEntry): number {
  const rewatches = Math.min(Math.max(entry.watchCount - 1, 0) * REWATCH_WEIGHT, REWATCH_WEIGHT_MAX);
  if (entry.rating !== null) return clamp((entry.rating - NEUTRAL_RATING) / 2, -1, 1) + rewatches;
  if (entry.watchCount > 0) return UNRATED_WATCH_WEIGHT + rewatches;
  if (entry.dismissed) return DISMISSED_WEIGHT;
  if (entry.onWatchlist) return WATCHLIST_WEIGHT;
  return 0;
}

export function signalWeight(entry: ScoringEntry): number {
  const weight = baseWeight(entry);
  return entry.favourite ? Math.max(weight, 1) + FAVOURITE_BONUS : weight;
}

export function billingWeight(ordering: number): number {
  return 1 / (1 + BILLING_STEP * (Math.max(ordering, 1) - 1));
}

export function inverseDocumentFrequency(documentFrequency: number, catalogSize: number): number {
  if (catalogSize <= 0) return 0;
  return Math.max(0, Math.log(catalogSize / (1 + Math.max(documentFrequency, 0))));
}

export function mildIdf(documentFrequency: number, catalogSize: number): number {
  if (catalogSize <= 1) return 1;
  return 0.5 + (0.5 * inverseDocumentFrequency(documentFrequency, catalogSize)) / Math.log(catalogSize);
}

export function bayesianRating(
  rating: number,
  votes: number,
  catalogMean: number,
  priorVotes = BAYES_PRIOR_VOTES,
): number {
  const total = votes + priorVotes;
  if (total <= 0) return catalogMean;
  return (votes * rating + priorVotes * catalogMean) / total;
}

export function qualityScore(bayes: number, catalogMean: number): number {
  return clamp((bayes - catalogMean) / Math.max(10 - catalogMean, 0.1), 0, 1);
}

export function peopleNorm(totalWeight: number): number {
  return Math.max(1, Math.sqrt(totalWeight / PEOPLE_NORM_SIGNALS));
}

export function peopleScore(people: Map<string, number>, features: MovieFeature[]): number {
  let raw = 0;
  for (const feature of features) {
    if (feature.type === "genre" || feature.type === "decade") continue;
    const weight = people.get(feature.key);
    if (weight !== undefined) raw += weight * PERSON_WEIGHTS[feature.type] * feature.billing;
  }
  return Math.tanh(raw / PEOPLE_SCALE);
}

export function relativeAffinities(raw: Map<string, number>): Map<string, number> {
  const top = Math.max(0, ...raw.values());
  const result = new Map<string, number>();
  if (top <= 0) return result;
  for (const [key, value] of raw) result.set(key, clamp(value / top, -1, 1));
  return result;
}

export function genreFit(affinity: Map<string, number>, genres: string[]): { fit: number; damping: number } {
  if (genres.length === 0 || affinity.size === 0) return { fit: 0, damping: 1 };
  const values = genres.map((genre) => affinity.get(genre) ?? 0);
  const best = Math.max(...values);
  const mean = values.reduce((sum, value) => sum + value, 0) / values.length;
  return {
    fit: (best + mean) / 2,
    damping: GENRE_DAMPING_MIN + (1 - GENRE_DAMPING_MIN) * clamp(best, 0, 1),
  };
}

export function similarityScore(parts: ScoreParts): number {
  return (
    parts.genreDamping * PEOPLE_SCORE_WEIGHT * parts.people +
    GENRE_SCORE_WEIGHT * parts.genreFit +
    DECADE_SCORE_WEIGHT * parts.decadeFit
  );
}

export function recommendationScore(parts: ScoreParts): number {
  return similarityScore(parts) + parts.genreDamping * QUALITY_SCORE_WEIGHT * parts.quality;
}

export function matchPercent(score: number, k: number): number {
  if (Number.isNaN(score) || score <= 0 || !(k > 0)) return MATCH_PERCENT_MIN;
  const raw = 1 + (MATCH_PERCENT_MAX - 1) * (1 - Math.exp(-score / k));
  return clamp(Math.round(raw), MATCH_PERCENT_MIN, MATCH_PERCENT_MAX);
}

export function sameFranchise(a: Credits, b: Credits): boolean {
  const writers = a.writers.filter((writer) => b.writers.includes(writer)).length;
  if (writers >= FRANCHISE_MIN_WRITERS) return true;
  return writers >= 1 && a.directors.some((director) => b.directors.includes(director));
}

export function diversify<T>(
  items: T[],
  creditsOf: (item: T) => Credits,
  limit: number,
  window = DIVERSITY_WINDOW,
): T[] {
  const directorCounts = new Map<string, number>();
  const picked: { credits: Credits; cluster: number }[] = [];
  const clusterSizes = new Map<number, number>();
  const result: T[] = [];
  for (const item of items) {
    if (result.length >= limit) break;
    const credits = creditsOf(item);
    const capped = result.length < window;
    if (capped && credits.directors.some((director) => (directorCounts.get(director) ?? 0) >= DIRECTOR_CAP)) continue;
    const linked = new Set(
      picked.filter((other) => sameFranchise(credits, other.credits)).map((other) => other.cluster),
    );
    const size = [...linked].reduce((sum, cluster) => sum + (clusterSizes.get(cluster) ?? 0), 1);
    if (capped && size > FRANCHISE_CAP) continue;
    const cluster = picked.length;
    for (const other of picked) if (linked.has(other.cluster)) other.cluster = cluster;
    for (const old of linked) clusterSizes.delete(old);
    clusterSizes.set(cluster, size);
    picked.push({ credits, cluster });
    for (const director of credits.directors) directorCounts.set(director, (directorCounts.get(director) ?? 0) + 1);
    result.push(item);
  }
  return result;
}

export const MATCH_TOP_TARGET = 92;
export const MATCH_TOP_MIN = 86;
export const MATCH_TOP_MAX = 96;
export const MATCH_K_REFERENCE = 0.55;
export const COLD_START_TOP = 92;
export const COLD_START_BOTTOM = 70;

function percentAnchor(percent: number): number {
  return -Math.log(1 - (percent - 1) / (MATCH_PERCENT_MAX - 1));
}

export function calibrateMatchK(topScore: number, reference = MATCH_K_REFERENCE): number {
  if (!Number.isFinite(topScore) || topScore <= 0) return reference;
  const blended = Math.sqrt((topScore / percentAnchor(MATCH_TOP_TARGET)) * reference);
  return clamp(blended, topScore / percentAnchor(MATCH_TOP_MAX), topScore / percentAnchor(MATCH_TOP_MIN));
}

export function coldStartScore(matchingGenres: number, quality: number): number {
  return matchingGenres + clamp(quality, 0, 0.999);
}

export function coldStartPercent(rank: number, count: number): number {
  const share = count > 1 ? clamp(rank / (count - 1), 0, 1) : 0;
  return Math.round(COLD_START_TOP - (COLD_START_TOP - COLD_START_BOTTOM) * share);
}
