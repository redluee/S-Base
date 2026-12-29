import type { PhotoAsset } from "@backend/types/photos";
import { groupBy } from "../../timeline/month-groups";

export interface EventDay {
  date: string;
  places: string[];
  assets: PhotoAsset[];
}

/** Oldest first; expects the newest-first order of the API. */
export function eventDays(assets: PhotoAsset[]): { ordered: PhotoAsset[]; days: EventDay[] } {
  const ordered = [...assets].sort((a, b) => a.takenAt.localeCompare(b.takenAt));
  const days = groupBy(ordered, (asset) => asset.takenAt.slice(0, 10)).map((group) => ({
    date: group.key,
    places: [...new Set(group.items.flatMap((asset) => (asset.place ? [asset.place.name] : [])))],
    assets: group.items,
  }));
  return { ordered, days };
}
