import { PHOTO_COLORS } from "@backend/shared/photos";

export const SEARCH_EXAMPLES = ["hond in de sneeuw", "blue car", "zonsondergang", "pizza", "sailboat", "video", "vorige zomer"];

export function searchHref(query: string): string {
  return `/photos/search?q=${encodeURIComponent(query.trim())}`;
}

/** Clicking a colour dot searches for that colour, keeping the other words of the query. */
export function withColor(query: string, color: string): string {
  const colorWords: string[] = PHOTO_COLORS.flatMap((entry) => [entry.key, entry.en]);
  const rest = query.split(/\s+/).filter((word) => word && !colorWords.includes(word.toLowerCase()));
  return [color, ...rest].join(" ");
}
