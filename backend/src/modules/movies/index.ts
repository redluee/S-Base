import { CatalogConnection } from "./catalog-db";
import { MoviesCatalog } from "./movies-catalog";
import { MoviesImporter } from "./movies-import";
import { MoviesLibrary } from "./movies-library";
import { MoviesMedia } from "./movies-media";
import { MoviesProviders } from "./movies-providers";
import { MoviesRecommend } from "./movies-recommend";

export class MoviesService {
  readonly connection = new CatalogConnection();
  readonly media = new MoviesMedia(this.connection);
  readonly library: MoviesLibrary = new MoviesLibrary(this.connection, this.media, (userId, tconsts) =>
    this.recommend.matchMany(userId, tconsts),
  );
  readonly recommend: MoviesRecommend = new MoviesRecommend(this.connection, this.library, this.media);
  readonly providers = new MoviesProviders(this.media);
  readonly catalog = new MoviesCatalog(this.connection, this.media, this.library, this.recommend, this.providers);
  readonly importer = new MoviesImporter(this.connection);
}
