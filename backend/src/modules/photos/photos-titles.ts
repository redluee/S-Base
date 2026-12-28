import type { Cluster } from "./photos-cluster";

const MIN_SHARE = 0.1;
const MAX_TRIP_PLACES = 2;

export interface TitlePlace {
  name: string;
  country: string | null;
}

export function suggestTitle(cluster: Cluster, placeOf: (assetId: string) => TitlePlace | undefined): string {
  const counts = new Map<string, number>();
  const countries = new Set<string | null>();
  const places = cluster.ids.flatMap((id) => placeOf(id) ?? []);
  for (const { name } of places) counts.set(name, (counts.get(name) ?? 0) + 1);
  if (cluster.kind === "occasion") {
    return [...counts].sort((a, b) => b[1] - a[1])[0]?.[0] ?? "";
  }
  const kept = [...counts].filter(([, count]) => count >= places.length * MIN_SHARE).map(([name]) => name);
  if (kept.length <= MAX_TRIP_PLACES) return kept.join(", ");
  for (const place of places) if (kept.includes(place.name)) countries.add(place.country);
  const named = [...countries].filter((country) => country !== null);
  if (named.length === countries.size && named.length <= MAX_TRIP_PLACES) return named.join(", ");
  return kept
    .sort((a, b) => (counts.get(b) ?? 0) - (counts.get(a) ?? 0))
    .slice(0, MAX_TRIP_PLACES)
    .join(", ");
}
