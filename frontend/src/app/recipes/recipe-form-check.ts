import { t } from "@/lib/lang";
import type { IngredientRow } from "./recipe-ingredient-list";

interface RecipeFields {
  name: string;
  cookingTime: string;
  ingredients: IngredientRow[];
}

export type RecipeFormErrors = Record<string, string>;

export const isFilledIngredient = (row: IngredientRow) => row.name.trim() !== "" || row.quantity.trim() !== "";

/** Problems per field: "name", "cookingTime", "<row id>-name" and "<row id>-quantity", in the order of the form. */
export function checkRecipeForm({ name, cookingTime, ingredients }: RecipeFields): RecipeFormErrors {
  const errors: RecipeFormErrors = {};
  if (!name.trim()) errors.name = t("Recipe name is required.");
  if (cookingTime !== "" && !(Number(cookingTime) >= 0)) {
    errors.cookingTime = t("Cooking time cannot be negative.");
  }
  const names = new Set<string>();
  for (const row of ingredients.filter(isFilledIngredient)) {
    const ingredient = row.name.trim();
    if (!ingredient) errors[`${row.id}-name`] = t("Ingredient name is required.");
    else if (names.has(ingredient)) errors[`${row.id}-name`] = t("recipes.ingredientTwice", { name: ingredient });
    names.add(ingredient);
    if (!(Number(row.quantity) > 0)) errors[`${row.id}-quantity`] = t("Quantity must be greater than 0.");
  }
  return errors;
}

export function fieldIdOf(errorKey: string): string {
  if (errorKey.endsWith("-name")) return `ing-name-${errorKey.slice(0, -"-name".length)}`;
  if (errorKey.endsWith("-quantity")) return `ing-qty-${errorKey.slice(0, -"-quantity".length)}`;
  return errorKey;
}
