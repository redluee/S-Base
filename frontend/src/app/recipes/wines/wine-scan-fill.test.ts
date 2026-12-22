import { describe, expect, it } from "bun:test";
import { fillField, scannedFields } from "./wine-scan-fill";

describe("fillField", () => {
  it("fills an empty field", () => {
    expect(fillField(" ", "", "Malbec")).toBe("Malbec");
  });

  it("keeps what the user typed", () => {
    expect(fillField("Merlot", "", "Malbec")).toBe("Merlot");
    expect(fillField("Merlot", "Syrah", "Malbec")).toBe("Merlot");
  });

  it("replaces the result of an earlier scan, also with nothing", () => {
    expect(fillField("Syrah", "Syrah", "Malbec")).toBe("Malbec");
    expect(fillField("Syrah", "Syrah", "")).toBe("");
  });
});

describe("scannedFields", () => {
  it("turns missing values into empty form values", () => {
    expect(scannedFields({ brand: "Salentein", type: null, variety: null, vintage: 2019, countryRegion: null })).toEqual({
      brand: "Salentein",
      type: "",
      variety: "",
      vintage: "2019",
      countryRegion: "",
    });
  });
});
