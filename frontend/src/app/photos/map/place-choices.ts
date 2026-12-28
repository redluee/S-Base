import { normalizeSearchString } from "@backend/shared/search";
import type { PhotoPlace } from "@backend/types/photos";

/** Search results plus "save what I typed as my own place", unless an own or found place already has that name. */
export function placeChoices(places: PhotoPlace[], query: string): PhotoPlace[] {
  const name = query.trim();
  if (!name) return places;
  const wanted = normalizeSearchString(name);
  if (places.some((place) => normalizeSearchString(place.name) === wanted)) return places;
  return [...places, { id: null, name, country: null, lat: null, lon: null, custom: true, count: 0 }];
}
