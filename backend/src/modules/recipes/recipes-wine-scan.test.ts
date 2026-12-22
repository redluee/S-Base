import { afterEach, describe, expect, it } from "bun:test";
import type { JsonGenerationRequest } from "../../lib/gemini";
import { removeUpload, saveUpload } from "../../utils/uploads";
import { RecipeWineScanner, toWineScan } from "./recipes-wine-scan";

const sample = {
  brand: "  Salentein  Barrel Selection ",
  type: "red",
  variety: "Malbec",
  vintage: 2019,
  countryRegion: "Argentinië, Mendoza",
};
const empty = { brand: null, type: null, variety: null, vintage: null, countryRegion: null };
const saved: string[] = [];

async function savePhoto(name: string) {
  const { filename, filePath } = await saveUpload({ file: new File(["photo"], name) }, "recipes", ["jpg", "gif"]);
  saved.push(filename);
  return filePath;
}

afterEach(async () => {
  for (const filename of saved.splice(0)) await removeUpload(filename);
});

describe("toWineScan", () => {
  it("normalises the recognised label", () => {
    expect(toWineScan(sample)).toEqual({
      brand: "Salentein Barrel Selection",
      type: "red",
      variety: "Malbec",
      vintage: 2019,
      countryRegion: "Argentinië, Mendoza",
    });
  });

  it("drops values the wine form would not accept", () => {
    expect(toWineScan({ brand: 5, type: "orange", variety: " ", vintage: 1789, countryRegion: null })).toEqual(empty);
    expect(toWineScan({ vintage: new Date().getFullYear() + 1 })).toEqual(empty);
    expect(toWineScan("nonsense")).toEqual(empty);
  });
});

describe("RecipeWineScanner", () => {
  it("sends the uploaded photo and returns the label data", async () => {
    const requests: JsonGenerationRequest[] = [];
    const scanner = new RecipeWineScanner(async (request) => {
      requests.push(request);
      return sample;
    });
    expect((await scanner.fromUpload(await savePhoto("etiket.jpg"))).variety).toBe("Malbec");
    expect(requests[0].image).toEqual({ mimeType: "image/jpeg", data: Buffer.from("photo").toString("base64") });
  });

  it("rejects photos it may not or cannot read without calling the model", async () => {
    let calls = 0;
    const scanner = new RecipeWineScanner(async () => {
      calls++;
      return sample;
    });
    for (const url of [
      "https://example.com/wine.jpg",
      "/api/uploads/../sbase.db",
      "/api/uploads/cashflow_00000000-0000-0000-0000-000000000000.jpg",
    ]) {
      await expect(scanner.fromUpload(url)).rejects.toMatchObject({
        status: 400,
        key: "recipes.winePhotoNotUploaded",
      });
    }
    await expect(scanner.fromUpload(await savePhoto("etiket.gif"))).rejects.toMatchObject({
      status: 400,
      key: "recipes.winePhotoUnsupported",
    });
    await expect(
      scanner.fromUpload("/api/uploads/wine_00000000-0000-0000-0000-000000000000.jpg"),
    ).rejects.toMatchObject({ status: 404, key: "recipes.winePhotoNotFound" });
    expect(calls).toBe(0);
  });

  it("reports a photo without a readable label", async () => {
    const scanner = new RecipeWineScanner(async () => ({ ...empty, type: "red" }));
    await expect(scanner.fromUpload(await savePhoto("kat.jpg"))).rejects.toMatchObject({
      status: 422,
      key: "recipes.wineLabelNotRecognized",
    });
  });
});
