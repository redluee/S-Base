import { describe, expect, it, beforeEach } from "bun:test";
import { existsSync } from "fs";
import { basename } from "path";
import { setupTestDb } from "../../test-utils";
import { NotFoundError, ValidationError } from "../../utils/errors";
import { removeUpload, saveUpload, uploadPath } from "../../utils/uploads";
import { RecipesService } from "./index";
import type { RecipeWines } from "./recipes-wines";

describe("RecipeWines", () => {
  let wineService: RecipeWines;
  let adminId: number;

  beforeEach(async () => {
    const ids = await setupTestDb();
    adminId = ids.adminId;
    wineService = new RecipesService().wines;
  });

  it("validates mandatory fields and enum values when creating a wine", () => {
    expect(() => wineService.create(adminId, { brand: "", type: "red", variety: "Merlot" })).toThrow(
      new ValidationError("recipes.wineBrandRequired"),
    );

    expect(() => wineService.create(adminId, { brand: "Bordeaux", type: "invalid_type", variety: "Merlot" })).toThrow(
      new ValidationError("recipes.invalidWineType"),
    );

    expect(() =>
      wineService.create(adminId, { brand: "Bordeaux", type: "red", variety: "", purchaseLocation: "supermarket" }),
    ).toThrow(new ValidationError("recipes.wineVarietyRequired"));

    expect(() =>
      wineService.create(adminId, {
        brand: "Bordeaux",
        type: "red",
        variety: "Merlot",
        purchaseLocation: "invalid_loc",
      }),
    ).toThrow(new ValidationError("recipes.invalidPurchaseLocation"));
  });

  it("creates, retrieves, updates, and deletes wines", async () => {
    const wine = wineService.create(adminId, {
      brand: "Rioja Gran Reserva",
      type: "red",
      variety: "Tempranillo",
      vintage: 2016,
      countryRegion: "Spanje, Rioja",
      purchaseLocation: "wine_shop",
      rating: 9,
    });

    expect(wine.wineId).toBeDefined();
    expect(wine.brand).toBe("Rioja Gran Reserva");

    const fetched = wineService.getById(wine.wineId);
    expect(fetched.vintage).toBe(2016);

    const updated = await wineService.update(wine.wineId, {
      rating: 10,
      notes: "Uitstekende rijpheid",
    });
    expect(updated.rating).toBe(10);
    expect(updated.notes).toBe("Uitstekende rijpheid");

    const list = wineService.list({ type: "red", q: "Rioja" });
    expect(list.some((w) => w.wineId === wine.wineId)).toBe(true);

    const removeRes = await wineService.remove(wine.wineId);
    expect(removeRes).toEqual({ success: true });
    expect(() => wineService.getById(wine.wineId)).toThrow(new NotFoundError("recipes.wineNotFound"));
    await expect(wineService.update(wine.wineId, { rating: 1 })).rejects.toThrow(NotFoundError);
  });

  it("checks an update as strictly as a new wine", async () => {
    const { wineId } = wineService.create(1, { brand: "Huiswijn", type: "white", variety: "Blend" });
    await expect(wineService.update(wineId, { brand: " " })).rejects.toThrow("recipes.wineBrandRequired");
    await expect(wineService.update(wineId, { variety: "" })).rejects.toThrow("recipes.wineVarietyRequired");
    await expect(wineService.update(wineId, { vintage: 19 })).rejects.toThrow("recipes.invalidVintage");
    expect((await wineService.update(wineId, { vintage: 2019 })).vintage).toBe(2019);
    expect((await wineService.update(wineId, { vintage: null })).vintage).toBeNull();
  });

  it("deletes a photo once no wine uses it, and never a file of another module", async () => {
    const save = async (owner: "recipes" | "cashflow") =>
      (await saveUpload({ file: new File(["photo"], "a.jpg") }, owner, ["jpg"])).filePath;
    const onDisk = (url: string) => existsSync(uploadPath(basename(url)));
    const add = (imageUrl: string) =>
      wineService.create(adminId, { brand: "A", type: "red", variety: "Merlot", imageUrl }).wineId;
    const [shared, next, receipt] = [await save("recipes"), await save("recipes"), await save("cashflow")];
    const [first, second, third] = [add(shared), add(shared), add(receipt)];
    try {
      await wineService.update(first, { notes: "Same photo" });
      await wineService.update(first, { imageUrl: next });
      expect(onDisk(shared)).toBe(true);
      await wineService.remove(second);
      await wineService.remove(third);
      expect([shared, next, receipt].map(onDisk)).toEqual([false, true, true]);
      await wineService.update(first, { imageUrl: null });
      expect(onDisk(next)).toBe(false);
    } finally {
      for (const url of [shared, next, receipt]) await removeUpload(basename(url));
    }
  });
});
