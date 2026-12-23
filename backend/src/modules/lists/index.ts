import type { PreviewDeps } from "./link-fetch";
import { ListsCatalog } from "./lists-catalog";
import { ListsImages } from "./lists-images";
import { ListsItems } from "./lists-items";
import { ListsLifecycle } from "./lists-lifecycle";
import { ListsOverview } from "./lists-overview";
import { ListsPreviews } from "./lists-previews";
import { ListsRuns } from "./lists-runs";

export class ListsService {
  readonly overview = new ListsOverview();
  readonly catalog = new ListsCatalog();
  readonly items = new ListsItems();
  readonly runs = new ListsRuns();
  readonly lifecycle = new ListsLifecycle();
  readonly images = new ListsImages();
  readonly previews: ListsPreviews;

  constructor(previewDeps?: PreviewDeps) {
    this.previews = new ListsPreviews(previewDeps);
  }
}
