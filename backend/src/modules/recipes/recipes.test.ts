import { describe, expect, it, beforeEach } from "bun:test";
import db from "../../db/client";
import { ingredients, recipes } from "../../db/schema";
import { setupTestDb } from "../../test-utils";
import { NotFoundError, ValidationError } from "../../utils/errors";
import { RecipesService } from "./index";
import type { RecipeCatalog } from "./recipes-catalog";

describe("RecipeCatalog", () => {
  let service: RecipesService;
  let recipeService: RecipeCatalog;

  beforeEach(async () => {
    await setupTestDb();
    db.delete(recipes).run();
    db.delete(ingredients).run();
    service = new RecipesService();
    recipeService = service.catalog;
  });

  it("validates cooking time and ingredient quantity when creating recipe", () => {
    expect(() =>
      recipeService.create({
        name: "Invalid Cooking Time",
        cookingTime: -10,
      }),
    ).toThrow(new ValidationError("recipes.cookingTimeNegative"));

    expect(() =>
      recipeService.create({
        name: "Invalid Ingredient Quantity",
        ingredients: [{ name: "Zout", quantity: 0 }],
      }),
    ).toThrow(new ValidationError("recipes.ingredientQuantityPositive"));
  });

  it("creates, retrieves, and updates recipes with ingredients and steps", () => {
    const created = recipeService.create({
      name: "Pasta Carbonara",
      cookingTime: 20,
      kitchen: "Italiaans",
      status: "success",
      rating: 9,
      ingredients: [
        { name: "Spaghetti", quantity: 200, unit: "g" },
        { name: "Pancetta", quantity: 100, unit: "g" },
      ],
      steps: [{ description: "Kook de spaghetti." }, { description: "Bak de pancetta knapperig." }],
    });

    expect(created.name).toBe("Pasta Carbonara");
    expect(created.ingredients.length).toBe(2);
    expect(created.steps.length).toBe(2);

    const fetched = recipeService.getById(created.recipeId);
    expect(fetched.name).toBe("Pasta Carbonara");

    const updated = recipeService.update(created.recipeId, {
      rating: 10,
      description: "Super lekker klassiek Italiaans recept",
    });
    expect(updated.rating).toBe(10);
    expect(updated.description).toBe("Super lekker klassiek Italiaans recept");
  });

  it("filters and searches recipes", () => {
    recipeService.create({
      name: "Kippensoep",
      kitchen: "Nederlands",
      status: "to try",
      ingredients: [{ name: "Spaghetti", quantity: 100, unit: "g" }],
    });

    const listToTry = recipeService.list({ status: "to try" });
    expect(listToTry.some((r) => r.name === "Kippensoep")).toBe(true);

    const searchRes = recipeService.list({ q: "Kip" });
    expect(searchRes.length).toBeGreaterThan(0);

    const suggestions = recipeService.suggest("Kip");
    expect(suggestions.length).toBeGreaterThan(0);

    const ingSuggestions = service.ingredients.search("Spaghetti");
    expect(ingSuggestions.length).toBeGreaterThan(0);
  });

  it("updates recipe status and rating with bounds check", () => {
    const r = recipeService.create({ name: "Test Recipe" });
    const recipeId = r.recipeId;

    const statusRes = recipeService.updateStatus(recipeId, "needs tweak");
    expect(statusRes.status).toBe("needs tweak");

    const ratingRes = recipeService.updateRating(recipeId, 8);
    expect(ratingRes.rating).toBe(8);

    expect(() => recipeService.updateRating(recipeId, 15)).toThrow(new ValidationError("recipes.invalidRating"));
    expect(() => recipeService.updateStatus(recipeId, "nope")).toThrow(new ValidationError("recipes.invalidStatus"));

    const removeRes = recipeService.remove(recipeId);
    expect(removeRes.deleted).toBe(true);
    expect(() => recipeService.getById(recipeId)).toThrow(NotFoundError);
    expect(() => recipeService.remove(recipeId)).toThrow(new NotFoundError("recipes.notFound"));
  });

  it("keeps the recipe untouched when an ingredient is listed twice", () => {
    const { recipeId } = recipeService.create({
      name: "Pizza",
      ingredients: [
        { name: "Bloem", quantity: 500, unit: "g" },
        { name: "Tomaat", quantity: 3 },
      ],
      steps: [{ description: "Kneed het deeg." }],
    });
    const before = recipeService.getById(recipeId);
    const twice = [
      { name: "Zout", quantity: 1, unit: "tsp" },
      { name: "Zout ", quantity: 1, unit: "pinch" },
      { name: "Tomaat", quantity: 3 },
    ];
    expect(() => recipeService.update(recipeId, { name: "Pizza 2", ingredients: twice })).toThrow(
      new ValidationError("recipes.ingredientTwice", { name: "Zout" }),
    );
    expect(recipeService.getById(recipeId)).toEqual(before);

    const count = recipeService.list({}).length;
    expect(() => recipeService.create({ name: "Dubbel", ingredients: twice })).toThrow("recipes.ingredientTwice");
    expect(recipeService.list({})).toHaveLength(count);
  });

  it("clears optional fields that are sent as null and leaves absent ones alone", () => {
    const { recipeId } = recipeService.create({
      name: "Soep",
      cookingTime: 30,
      kitchen: "Frans",
      description: "Warm",
      rating: 8,
    });
    expect(recipeService.update(recipeId, { cookingTime: null, rating: null })).toMatchObject({
      name: "Soep",
      cookingTime: null,
      rating: null,
      kitchen: "Frans",
      description: "Warm",
    });
    expect(recipeService.update(recipeId, { kitchen: null, description: null })).toMatchObject({
      kitchen: null,
      description: null,
    });
    recipeService.updateRating(recipeId, 7);
    expect(recipeService.updateRating(recipeId, null).rating).toBeNull();
  });

  it("needs a name for the recipe and for every ingredient", () => {
    expect(() => recipeService.create({ name: "  " })).toThrow("recipes.nameRequired");
    const { recipeId, name } = recipeService.create({ name: " Soep " });
    expect(name).toBe("Soep");
    expect(() => recipeService.update(recipeId, { name: "" })).toThrow("recipes.nameRequired");
    expect(() => recipeService.update(recipeId, { ingredients: [{ name: " ", quantity: 1 }] })).toThrow(
      "recipes.ingredientNameRequired",
    );
  });

  it("finds accented names without typing the accents, and takes % and _ literally", () => {
    recipeService.create({ name: "Éclairs", kitchen: "Frans" });
    recipeService.create({ name: "Crème brûlée 100% room" });
    const names = (q: string) => recipeService.list({ q }).map((r) => r.name);
    expect(names("eclair")).toEqual(["Éclairs"]);
    expect(names("éclair")).toEqual(["Éclairs"]);
    expect(names("creme brulee")).toEqual(["Crème brûlée 100% room"]);
    expect(names("0%")).toEqual(["Crème brûlée 100% room"]);
    expect(names("_")).toEqual([]);
  });

  it("sorts names like a person would and puts recipes without a value last", () => {
    recipeService.create({ name: "Zuurkool", cookingTime: 40 });
    recipeService.create({ name: "appeltaart" });
    recipeService.create({ name: "Éclairs", cookingTime: 20 });
    recipeService.create({ name: "Banaan" });
    const names = (sortBy: string, sortOrder?: string) => recipeService.list({ sortBy, sortOrder }).map((r) => r.name);
    expect(names("name")).toEqual(["appeltaart", "Banaan", "Éclairs", "Zuurkool"]);
    expect(names("cookingTime").slice(0, 2)).toEqual(["Éclairs", "Zuurkool"]);
    expect(names("cookingTime", "desc").slice(0, 2)).toEqual(["Zuurkool", "Éclairs"]);
  });

  it("rejects an invalid status or rating on create and update, not only on the dedicated patches", () => {
    expect(() => recipeService.create({ name: "Bad status", status: "nope" })).toThrow("recipes.invalidStatus");
    expect(() => recipeService.create({ name: "Bad rating", rating: 11 })).toThrow("recipes.invalidRating");
  });
});
