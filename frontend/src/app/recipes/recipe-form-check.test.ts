import { describe, expect, test } from "bun:test";
import { checkRecipeForm, fieldIdOf } from "./recipe-form-check";

const row = (id: string, name: string, quantity = "1") => ({ id, name, quantity, unit: "pcs", isOptional: false });

describe("checkRecipeForm", () => {
  test("accepts a complete recipe and ignores empty rows", () => {
    const ingredients = [row("a", "Ui"), row("b", "", "")];
    expect(checkRecipeForm({ name: "Soep", cookingTime: "", ingredients })).toEqual({});
  });

  test("points at every field with a problem, first one first", () => {
    const ingredients = [row("a", "", "2"), row("b", "Zout", "0"), row("c", "Zout ")];
    const errors = checkRecipeForm({ name: " ", cookingTime: "-1", ingredients });
    expect(Object.keys(errors)).toEqual(["name", "cookingTime", "a-name", "b-quantity", "c-name"]);
    expect(errors["c-name"]).toContain("Zout");
    expect(Object.keys(errors).map(fieldIdOf)).toEqual(["name", "cookingTime", "ing-name-a", "ing-qty-b", "ing-name-c"]);
  });
});
