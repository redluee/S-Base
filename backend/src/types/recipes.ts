import type { RecipeCatalog } from "../modules/recipes/recipes-catalog";
import type { RecipeWines } from "../modules/recipes/recipes-wines";

export type Recipe = ReturnType<RecipeCatalog["list"]>[number];
export type FullRecipe = ReturnType<RecipeCatalog["getById"]>;
export type RecipeCreateInput = Parameters<RecipeCatalog["create"]>[0];
export type RecipeUpdateInput = Parameters<RecipeCatalog["update"]>[1];
export type Wine = ReturnType<RecipeWines["getById"]>;
export type WineCreateInput = Parameters<RecipeWines["create"]>[1];
export type WineUpdateInput = Parameters<RecipeWines["update"]>[1];
export type { RecipeDraft } from "../modules/recipes/recipes-import";
export type { WineScan } from "../modules/recipes/recipes-wine-scan";
