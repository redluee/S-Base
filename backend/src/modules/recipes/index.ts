import { RecipeCatalog } from "./recipes-catalog";
import { RecipeImporter } from "./recipes-import";
import { RecipeIngredients } from "./recipes-ingredients";
import { RecipeWineScanner } from "./recipes-wine-scan";
import { RecipeWines } from "./recipes-wines";

export class RecipesService {
  readonly ingredients = new RecipeIngredients();
  readonly catalog = new RecipeCatalog(this.ingredients);
  readonly wines = new RecipeWines();
  readonly wineScanner = new RecipeWineScanner();
  readonly importer = new RecipeImporter();
}
