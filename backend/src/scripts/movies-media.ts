import { CatalogConnection } from "../modules/movies/catalog-db";
import { MoviesMedia } from "../modules/movies/movies-media";

const DEFAULT_LIMIT = 10_000;

function limitArg(): number {
  const index = process.argv.indexOf("--limit");
  const value = index >= 0 ? Number(process.argv[index + 1]) : DEFAULT_LIMIT;
  return Number.isInteger(value) && value > 0 ? value : DEFAULT_LIMIT;
}

async function main() {
  const connection = new CatalogConnection();
  const media = new MoviesMedia(connection);
  if (!media.enabled()) throw new Error("Set TMDB_API_KEY or TMDB_READ_ACCESS_TOKEN to fetch movie media.");
  connection.require();
  const started = Date.now();
  const result = await media.enrichBulk({
    limit: limitArg(),
    onProgress: (done, total) => {
      if (done % 500 === 0 || done === total) console.log(`${done}/${total}`);
    },
  });
  console.log(
    `Checked ${result.checked} movies: ${result.found} found, ${result.missing} missing, ${result.errors} errors in ${((Date.now() - started) / 1000).toFixed(1)} s.`,
  );
  connection.close();
}

main().catch((error: unknown) => {
  console.error("Movies media enrichment failed:", error instanceof Error ? error.message : error);
  process.exit(1);
});
