import { beforeEach, describe, expect, it } from "bun:test";
import db from "../../db/client";
import { minorSettings } from "../../db/schema";
import { setupTestDb } from "../../test-utils";
import { MinorService } from "./index";

describe("minor settings", () => {
  const { settings } = new MinorService();
  let adminId: number;
  let testerId: number;

  beforeEach(async () => {
    ({ adminId, testerId } = await setupTestDb());
    db.delete(minorSettings).run();
  });

  it("starts empty without storing anything", () => {
    expect(settings.get(adminId)).toEqual({ userId: adminId, portfolioUrl: null, lastName: null });
    expect(db.select().from(minorSettings).all()).toEqual([]);
  });

  it("changes only the fields that are given and clears blank ones", () => {
    settings.save(adminId, { portfolioUrl: " https://example.com ", lastName: "Voorbeeld" });
    expect(settings.save(adminId, { lastName: "Anders" })).toMatchObject({
      portfolioUrl: "https://example.com",
      lastName: "Anders",
    });
    expect(settings.save(adminId, { portfolioUrl: "  " })).toMatchObject({ portfolioUrl: null, lastName: "Anders" });
    expect(settings.get(adminId)).toMatchObject({ portfolioUrl: null, lastName: "Anders" });
  });

  it("keeps the settings of each user apart", () => {
    settings.save(adminId, { lastName: "Een" });
    settings.save(testerId, { lastName: "Twee" });
    expect([settings.get(adminId).lastName, settings.get(testerId).lastName]).toEqual(["Een", "Twee"]);
  });
});
