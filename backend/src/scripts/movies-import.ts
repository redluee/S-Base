import { CatalogConnection } from "../modules/movies/catalog-db";
import { MoviesImporter } from "../modules/movies/movies-import";
import { AppError } from "../utils/errors";

function argValue(name: string): string | undefined {
  const index = process.argv.indexOf(name);
  return index >= 0 ? process.argv[index + 1] : undefined;
}

async function main() {
  const minVotes = argValue("--min-votes");
  const importer = new MoviesImporter(new CatalogConnection());
  const result = await importer.run({
    baseUrl: argValue("--base-url"),
    minVotes: minVotes ? Number(minVotes) : undefined,
    log: (line) => console.log(line),
  });
  console.log(
    `Imported ${result.movies} movies, ${result.people} people, ${result.genres} genres, ${result.credits} credits, kept ${result.media} media rows in ${(result.durationMs / 1000).toFixed(1)} s.`,
  );
}

main().catch((error: unknown) => {
  const details = error instanceof AppError ? ` ${JSON.stringify(error.details)}` : "";
  console.error("Movies import failed:", `${error instanceof Error ? error.message : String(error)}${details}`);
  process.exit(1);
});
