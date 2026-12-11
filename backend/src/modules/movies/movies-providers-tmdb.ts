import type { MovieProvider, MovieStreaming } from "../../types/movies";
import type { FetchLike } from "./movies-import-tsv";
import { retryAfterMs, TMDB_REQUEST_TIMEOUT_MS, type TmdbCredentials, tmdbRequest } from "./movies-media-tmdb";

export type TmdbProvidersResult =
  | { kind: "found"; streaming: MovieStreaming }
  | { kind: "error" }
  | { kind: "rateLimited"; retryAfterMs: number };

export const EMPTY_STREAMING: MovieStreaming = { providers: [], link: null };

export function tmdbProvidersRequest(tmdbId: number, credentials: TmdbCredentials) {
  return tmdbRequest(`/movie/${tmdbId}/watch/providers`, {}, credentials);
}

function provider(value: unknown): (MovieProvider & { priority: number }) | null {
  if (!value || typeof value !== "object") return null;
  const raw = value as Record<string, unknown>;
  if (typeof raw.provider_id !== "number") return null;
  if (typeof raw.provider_name !== "string" || raw.provider_name.trim() === "") return null;
  if (typeof raw.logo_path !== "string" || raw.logo_path.trim() === "") return null;
  const priority = typeof raw.display_priority === "number" ? raw.display_priority : Number.MAX_SAFE_INTEGER;
  return { id: raw.provider_id, name: raw.provider_name, logoPath: raw.logo_path, priority };
}

export function parseProvidersResponse(body: unknown, region: string): TmdbProvidersResult {
  if (!body || typeof body !== "object") return { kind: "error" };
  const results = (body as { results?: unknown }).results;
  if (!results || typeof results !== "object") return { kind: "error" };
  const local = (results as Record<string, unknown>)[region];
  if (!local || typeof local !== "object") return { kind: "found", streaming: EMPTY_STREAMING };
  const { flatrate, link } = local as { flatrate?: unknown; link?: unknown };
  const seen = new Set<number>();
  const providers = (Array.isArray(flatrate) ? flatrate : [])
    .map(provider)
    .filter((item): item is MovieProvider & { priority: number } => {
      if (!item || seen.has(item.id)) return false;
      seen.add(item.id);
      return true;
    })
    .sort((a, b) => a.priority - b.priority)
    .map(({ id, name, logoPath }) => ({ id, name, logoPath }));
  const distinct = providers.filter(
    (item) => !providers.some((other) => other !== item && item.name.startsWith(`${other.name} `)),
  );
  const safeLink = typeof link === "string" && link.startsWith("https://") ? link : null;
  return { kind: "found", streaming: { providers: distinct, link: safeLink } };
}

export async function tmdbProviders(
  fetcher: FetchLike,
  tmdbId: number,
  region: string,
  credentials: TmdbCredentials,
): Promise<TmdbProvidersResult> {
  const { url, init } = tmdbProvidersRequest(tmdbId, credentials);
  try {
    const response = await fetcher(url, { ...init, signal: AbortSignal.timeout(TMDB_REQUEST_TIMEOUT_MS) });
    if (response.status === 429)
      return { kind: "rateLimited", retryAfterMs: retryAfterMs(response.headers.get("retry-after")) };
    if (response.status === 404) return { kind: "found", streaming: EMPTY_STREAMING };
    if (!response.ok) return { kind: "error" };
    return parseProvidersResponse(await response.json(), region);
  } catch {
    return { kind: "error" };
  }
}
