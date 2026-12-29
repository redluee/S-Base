import { eq } from "drizzle-orm";
import db from "../../db/client";
import { ingredients, recipeIngredients, recipeSteps } from "../../db/schema";
import { ValidationError } from "../../utils/errors";
import { matchesSearch } from "../../utils/search";

export interface IngredientInput {
  name: string;
  quantity: number;
  unit?: string;
  sortOrder?: number;
  isOptional?: boolean;
}

export interface StepInput {
  description: string;
}

export class RecipeIngredients {
  search(q: string) {
    return db
      .select({ ingredientId: ingredients.ingredientId, name: ingredients.name })
      .from(ingredients)
      .where(matchesSearch(ingredients.name, q))
      .limit(8)
      .all();
  }

  assertValid(list: IngredientInput[] | undefined) {
    if (!list) return;
    const names = new Set<string>();
    for (const { name, quantity } of list) {
      const trimmed = name.trim();
      if (!trimmed) throw new ValidationError("recipes.ingredientNameRequired");
      if (!(quantity > 0)) throw new ValidationError("recipes.ingredientQuantityPositive");
      if (names.has(trimmed)) throw new ValidationError("recipes.ingredientTwice", { name: trimmed });
      names.add(trimmed);
    }
  }

  replaceIngredients(recipeId: number, list: IngredientInput[]) {
    db.delete(recipeIngredients).where(eq(recipeIngredients.recipeId, recipeId)).run();
    list.forEach((ing, i) => {
      const ingredient = this.findOrCreate(ing.name.trim());
      db.insert(recipeIngredients)
        .values({
          recipeId,
          ingredientId: ingredient.ingredientId,
          quantity: ing.quantity,
          unit: ing.unit,
          sortOrder: ing.sortOrder ?? i,
          isOptional: ing.isOptional ?? false,
        })
        .run();
    });
  }

  replaceSteps(recipeId: number, steps: StepInput[]) {
    db.delete(recipeSteps).where(eq(recipeSteps.recipeId, recipeId)).run();
    steps.forEach((step, i) => {
      db.insert(recipeSteps)
        .values({ recipeId, stepNumber: i + 1, description: step.description })
        .run();
    });
  }

  private findOrCreate(name: string) {
    const existing = db.select().from(ingredients).where(eq(ingredients.name, name)).get();
    return existing ?? db.insert(ingredients).values({ name }).returning().get();
  }
}
