import { SEARCH_QUERY_MAX } from "@backend/shared/movies";

export const SEARCH_DEBOUNCE_MS = 220;

/** The query sent to `/movies/search`: trimmed, inner whitespace collapsed, at most the backend limit; "" means no search. */
export function searchQuery(text: string): string {
  return text.trim().replace(/\s+/g, " ").slice(0, SEARCH_QUERY_MAX).trim();
}
