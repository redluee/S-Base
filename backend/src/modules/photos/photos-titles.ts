import type { Cluster } from "./photos-cluster";

const MIN_SHARE = 0.1;
const MAX_TRIP_PLACES = 3;

export function suggestTitle(cluster: Cluster, placeOf: (assetId: string) => string | undefined): string {
  const counts = new Map<string, number>();
  let located = 0;
  for (const id of cluster.ids) {
    const name = placeOf(id);
    if (!name) continue;
    located++;
    counts.set(name, (counts.get(name) ?? 0) + 1);
  }
  if (cluster.kind === "occasion") {
    return [...counts].sort((a, b) => b[1] - a[1])[0]?.[0] ?? "";
  }
  const kept = new Set(
    [...counts]
      .filter(([, count]) => count >= located * MIN_SHARE)
      .sort((a, b) => b[1] - a[1])
      .slice(0, MAX_TRIP_PLACES)
      .map(([name]) => name),
  );
  return [...counts.keys()].filter((name) => kept.has(name)).join(", ");
}
