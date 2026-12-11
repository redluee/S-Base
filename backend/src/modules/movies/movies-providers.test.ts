import { afterEach, describe, expect, it } from "bun:test";
import { mkdtempSync, rmSync } from "fs";
import { tmpdir } from "os";
import { join } from "path";
import { CatalogConnection } from "./catalog-db";
import { MoviesMedia, type TmdbCredentials } from "./movies-media";
import { PROVIDERS_ERROR_TTL_MS, PROVIDERS_TTL_MS, MoviesProviders } from "./movies-providers";
import { parseProvidersResponse, tmdbProvidersRequest } from "./movies-providers-tmdb";
import { createTestCatalog } from "./test-catalog";

const dirs: string[] = [];
const connections: CatalogConnection[] = [];

afterEach(() => {
  for (const connection of connections.splice(0)) connection.close();
  for (const dir of dirs.splice(0)) rmSync(dir, { recursive: true, force: true });
});

const netflix = { provider_id: 8, provider_name: "Netflix", logo_path: "/n.jpg", display_priority: 2 };
const videoland = { provider_id: 72, provider_name: "Videoland", logo_path: "/v.jpg", display_priority: 1 };

function body(nl: Record<string, unknown> | undefined) {
  return { id: 7, results: nl ? { NL: nl, US: { flatrate: [netflix] } } : { US: { flatrate: [netflix] } } };
}

function setup(handler: () => Response | Promise<Response>, credentials: TmdbCredentials = { readToken: "t" }) {
  const dir = mkdtempSync(join(tmpdir(), "movies-providers-"));
  dirs.push(dir);
  const connection = new CatalogConnection(createTestCatalog([], { path: join(dir, "catalog.db") }), 0);
  connections.push(connection);
  let calls = 0;
  let now = 1_000_000;
  const fetcher = async () => {
    calls++;
    return handler();
  };
  const media = new MoviesMedia(connection, { fetch: fetcher, credentials });
  const providers = new MoviesProviders(media, () => now);
  return {
    providers,
    media,
    calls: () => calls,
    advance: (ms: number) => {
      now += ms;
    },
  };
}

describe("parseProvidersResponse", () => {
  it("keeps only the region's subscription services, ordered by display priority", () => {
    const result = parseProvidersResponse(
      body({
        link: "https://www.themoviedb.org/movie/7/watch?locale=NL",
        flatrate: [netflix, videoland, netflix, { provider_id: 9, provider_name: "No logo" }],
        rent: [{ provider_id: 2, provider_name: "Apple TV", logo_path: "/a.jpg", display_priority: 0 }],
        buy: [{ provider_id: 3, provider_name: "Google Play", logo_path: "/g.jpg", display_priority: 0 }],
      }),
      "NL",
    );
    expect(result).toEqual({
      kind: "found",
      streaming: {
        providers: [
          { id: 72, name: "Videoland", logoPath: "/v.jpg" },
          { id: 8, name: "Netflix", logoPath: "/n.jpg" },
        ],
        link: "https://www.themoviedb.org/movie/7/watch?locale=NL",
      },
    });
  });

  it("answers an empty list when the region has no entry, and an error for a malformed body", () => {
    expect(parseProvidersResponse(body(undefined), "NL")).toEqual({
      kind: "found",
      streaming: { providers: [], link: null },
    });
    expect(parseProvidersResponse({ id: 7 }, "NL")).toEqual({ kind: "error" });
    expect(parseProvidersResponse(null, "NL")).toEqual({ kind: "error" });
  });

  it("hides a channel variant of a service that is already listed", () => {
    const channel = { provider_id: 1825, provider_name: "HBO Max Amazon Channel", logo_path: "/c.jpg" };
    const hbo = { provider_id: 1899, provider_name: "HBO Max", logo_path: "/h.jpg", display_priority: 3 };
    const result = parseProvidersResponse(body({ flatrate: [channel, hbo] }), "NL");
    expect(result.kind === "found" && result.streaming.providers.map((item) => item.name)).toEqual(["HBO Max"]);
    const alone = parseProvidersResponse(body({ flatrate: [channel] }), "NL");
    expect(alone.kind === "found" && alone.streaming.providers.map((item) => item.name)).toEqual([
      "HBO Max Amazon Channel",
    ]);
  });

  it("drops a link that is not https", () => {
    const result = parseProvidersResponse(body({ link: "javascript:alert(1)", flatrate: [netflix] }), "NL");
    expect(result.kind === "found" && result.streaming.link).toBeNull();
  });
});

describe("tmdbProvidersRequest", () => {
  it("uses the bearer token, or the api key without one", () => {
    const bearer = tmdbProvidersRequest(7, { readToken: "tok", apiKey: "key" });
    expect(bearer.url).toBe("https://api.themoviedb.org/3/movie/7/watch/providers");
    expect((bearer.init.headers as Record<string, string>).authorization).toBe("Bearer tok");
    expect(tmdbProvidersRequest(7, { apiKey: "key" }).url).toBe(
      "https://api.themoviedb.org/3/movie/7/watch/providers?api_key=key",
    );
  });
});

describe("MoviesProviders.lookup", () => {
  it("caches a result for a day", async () => {
    const { providers, calls, advance } = setup(() => Response.json(body({ flatrate: [netflix] })));
    const first = await providers.lookup(7);
    expect(first?.providers.map((provider) => provider.name)).toEqual(["Netflix"]);
    await providers.lookup(7);
    expect(calls()).toBe(1);
    advance(PROVIDERS_TTL_MS);
    await providers.lookup(7);
    expect(calls()).toBe(2);
  });

  it("keeps the previous result on an error and retries after a short pause", async () => {
    let fail = false;
    const { providers, calls, advance } = setup(() =>
      fail ? new Response("", { status: 500 }) : Response.json(body({ flatrate: [netflix] })),
    );
    await providers.lookup(7);
    advance(PROVIDERS_TTL_MS);
    fail = true;
    expect((await providers.lookup(7))?.providers).toHaveLength(1);
    expect(calls()).toBe(2);
    await providers.lookup(7);
    expect(calls()).toBe(2);
    advance(PROVIDERS_ERROR_TTL_MS);
    await providers.lookup(7);
    expect(calls()).toBe(3);
  });

  it("pauses the shared TMDB backoff on a 429", async () => {
    const { providers, media } = setup(() => new Response("", { status: 429, headers: { "retry-after": "5" } }));
    expect(await providers.lookup(7)).toBeNull();
    expect(media.backoff.paused()).toBe(true);
  });

  it("returns null without a TMDB id or credentials, without calling TMDB", async () => {
    const withKey = setup(() => Response.json(body({ flatrate: [netflix] })));
    expect(await withKey.providers.lookup(null)).toBeNull();
    const withoutKey = setup(() => Response.json(body({ flatrate: [netflix] })), {});
    expect(await withoutKey.providers.lookup(7)).toBeNull();
    expect(withKey.calls() + withoutKey.calls()).toBe(0);
  });

  it("gives up after the timeout and returns null", async () => {
    const { providers } = setup(() => new Promise<Response>(() => {}));
    expect(await providers.lookup(7, 10)).toBeNull();
  });
});
