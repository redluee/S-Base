import { afterEach, describe, expect, it } from "bun:test";
import { mkdtempSync, rmSync } from "fs";
import { tmpdir } from "os";
import { join } from "path";
import { movies } from "../../context";
import { CatalogConnection } from "./catalog-db";
import { ftsPrefixQuery, MoviesCatalog } from "./movies-catalog";
import { MoviesMedia } from "./movies-media";
import { createTestCatalog } from "./test-catalog";

const dirs: string[] = [];
const connections: CatalogConnection[] = [];

afterEach(() => {
  for (const connection of connections.splice(0)) connection.close();
  for (const dir of dirs.splice(0)) rmSync(dir, { recursive: true, force: true });
});

function setup(fetcher: (url: string) => Promise<Response>) {
  const dir = mkdtempSync(join(tmpdir(), "movies-catalog-"));
  dirs.push(dir);
  const path = createTestCatalog(
    [
      { tconst: "tt0000001", title: "Manbiki kazoku", year: 2018, directors: ["Hirokazu Kore-eda"] },
      { tconst: "tt0000002", title: "Other", year: 2000 },
    ],
    { path: join(dir, "catalog.db") },
  );
  const connection = new CatalogConnection(path, 0);
  connections.push(connection);
  const media = new MoviesMedia(connection, { fetch: fetcher, credentials: { readToken: "t" } });
  return { media, catalog: new MoviesCatalog(connection, media, movies.library, movies.recommend) };
}

describe("ftsPrefixQuery", () => {
  it("quotes every word token as a prefix and drops FTS syntax", () => {
    expect(ftsPrefixQuery("perfect days")).toBe('"perfect"* "days"*');
    expect(ftsPrefixQuery('le "samouraï" OR (x*)')).toBe('"le"* "samouraï"* "OR"* "x"*');
    expect(ftsPrefixQuery("schindler's")).toBe('"schindler"* "s"*');
    expect(ftsPrefixQuery(' "*^:- ')).toBeNull();
    expect(ftsPrefixQuery("a b c d e f g h i j")?.split(" ")).toHaveLength(8);
  });
});

describe("MoviesCatalog.detail", () => {
  it("fetches media on a cache miss and returns the English title and overview", async () => {
    const { catalog } = setup(async () =>
      Response.json({
        movie_results: [
          { id: 7, title: "Shoplifters", overview: "A family.", original_language: "ja", poster_path: "/p.jpg" },
        ],
      }),
    );
    const detail = await catalog.detail(1, "tt0000001");
    expect(detail).toMatchObject({
      title: "Shoplifters",
      originalTitle: "Manbiki kazoku",
      overview: "A family.",
      language: "ja",
      posterPath: "/p.jpg",
      backdropPath: null,
      directors: ["Hirokazu Kore-eda"],
    });
  });

  it("returns the movie without media when TMDB fails or is slow", async () => {
    const { catalog } = setup(async () => new Response("", { status: 500 }));
    expect(await catalog.detail(1, "tt0000002")).toMatchObject({ title: "Other", overview: null, backdropPath: null });
  });

  it("queues search results without media for a background fetch", async () => {
    const urls: string[] = [];
    const { catalog, media } = setup(async (url) => {
      urls.push(url);
      return Response.json({ movie_results: [] });
    });
    expect(catalog.search(1, "manbiki").items.map((movie) => movie.tconst)).toEqual(["tt0000001"]);
    await media.whenIdle();
    expect(urls).toHaveLength(1);
    expect(media.cached("tt0000001")?.status).toBe("missing");
  });
});
