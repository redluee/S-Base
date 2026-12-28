import { call, login } from "../test-http";
import { beforeEach, describe, expect, it } from "bun:test";
import { setupTestDb } from "../test-utils";

describe("recipe routes error contract", () => {
  let cookie: string;

  beforeEach(async () => {
    await setupTestDb();
    cookie = await login();
  });

  it("maps NotFoundError to 404 with an i18n key", async () => {
    for (const path of ["/api/recipes/999999", "/api/wines/999999"]) {
      const res = await call(cookie, "GET", path);
      expect(res.status).toBe(404);
    }
    expect(await (await call(cookie, "GET", "/api/wines/999999")).json()).toEqual({ error: "recipes.wineNotFound" });
    expect(await (await call(cookie, "DELETE", "/api/recipes/999999")).json()).toEqual({ error: "recipes.notFound" });
  });

  it("maps ValidationError to 400 with an i18n key", async () => {
    const res = await call(cookie, "POST", "/api/wines", { brand: "X", type: "orange", variety: "Y" });
    expect(res.status).toBe(400);
    expect(await res.json()).toEqual({ error: "recipes.invalidWineType" });

    const rating = await call(cookie, "PATCH", "/api/recipes/1/rating", { rating: 11 });
    expect(rating.status).toBe(400);
    expect(await rating.json()).toEqual({ error: "recipes.invalidRating" });
  });

  it("maps schema violations to 400 common.invalidRequest", async () => {
    const res = await call(cookie, "POST", "/api/wines", { brand: 5 });
    expect(res.status).toBe(400);
    expect(await res.json()).toEqual({ error: "common.invalidRequest" });

    const badId = await call(cookie, "GET", "/api/recipes/abc");
    expect(badId.status).toBe(400);
  });

  it("keeps the success shapes of create, update and delete", async () => {
    const created = (await (
      await call(cookie, "POST", "/api/wines", {
        brand: "Test",
        type: "red",
        variety: "Merlot",
        vintage: null,
        rating: null,
        imageUrl: null,
      })
    ).json()) as { brand: string; wineId: number };
    expect(created.brand).toBe("Test");
    const updated = (await (await call(cookie, "PUT", `/api/wines/${created.wineId}`, { notes: "ok" })).json()) as {
      notes: string;
    };
    expect(updated.notes).toBe("ok");
    expect(await (await call(cookie, "DELETE", `/api/wines/${created.wineId}`)).json()).toEqual({ success: true });
  });

  it("stores an ingredient without an amount as null, without a unit", async () => {
    const body = {
      name: "Zalmbonbon",
      ingredients: [
        { name: "Zalm", quantity: 200, unit: "g" },
        { name: "Zout", quantity: null, unit: "pcs" },
      ],
    };
    const created = (await (await call(cookie, "POST", "/api/recipes", body)).json()) as { recipeId: number };
    const recipe = await (await call(cookie, "GET", `/api/recipes/${created.recipeId}`)).json();
    expect(recipe).toMatchObject({
      ingredients: [
        { name: "Zalm", quantity: 200, unit: "g" },
        { name: "Zout", quantity: null, unit: null },
      ],
    });
  });

  it("checks authentication before validating the body", async () => {
    for (const [method, path] of [
      ["POST", "/api/wines"],
      ["PATCH", "/api/recipes/abc/rating"],
    ]) {
      const res = await call("", method, path, { brand: 5 });
      expect(res.status).toBe(401);
      expect(await res.json()).toEqual({ error: "common.unauthorized" });
    }
  });

  it("validates pasted recipe text before calling the AI", async () => {
    const res = await call(cookie, "POST", "/api/recipes/import", { text: "  " });
    expect(res.status).toBe(400);
    expect(await res.json()).toEqual({ error: "recipes.importTextRequired" });
  });

  it("validates the wine photo before calling the AI", async () => {
    const res = await call(cookie, "POST", "/api/wines/scan", { imageUrl: "https://example.com/wine.jpg" });
    expect(res.status).toBe(400);
    expect(await res.json()).toEqual({ error: "recipes.winePhotoNotUploaded" });
    expect((await call("", "POST", "/api/wines/scan", { imageUrl: "x" })).status).toBe(401);
  });
});
