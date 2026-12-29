import { describe, expect, it } from "bun:test";
import { clusterPins, clampView, fitView, MAX_SCALE, WORLD, zoomAt } from "./map-view";
import { placeChoices } from "./place-choices";

const size = { width: 400, height: 300 };
const pins = [
  { id: "a", x: 500, y: 300, count: 2 },
  { id: "b", x: 501, y: 300, count: 9 },
  { id: "c", x: 600, y: 300, count: 1 },
];

describe("clusterPins", () => {
  it("joins pins that overlap, at the position of the biggest one", () => {
    const [first, second] = clusterPins(pins, 2);
    expect(first).toMatchObject({ key: "b", x: 501, count: 11, ids: ["b", "a"] });
    expect(second).toMatchObject({ key: "c", count: 1 });
  });

  it("separates them again when zoomed in", () => {
    expect(clusterPins(pins, 100)).toHaveLength(3);
  });
});

describe("map view", () => {
  it("shows every point inside the viewport", () => {
    const view = fitView(pins, size);
    for (const pin of pins) {
      const x = pin.x * view.scale + view.x;
      expect(x).toBeGreaterThanOrEqual(0);
      expect(x).toBeLessThanOrEqual(size.width);
    }
  });

  it("never leaves the world or passes the zoom limits", () => {
    const out = clampView({ scale: 0.001, x: 900, y: 900 }, size);
    expect(out).toEqual({ scale: size.width / WORLD, x: 0, y: 0 });
    expect(zoomAt({ scale: 100, x: 0, y: 0 }, 1000, { x: 0, y: 0 }, size).scale).toBe(MAX_SCALE);
  });

  it("keeps the point under the cursor in place while zooming", () => {
    const before = { scale: 2, x: -500, y: -400 };
    const after = zoomAt(before, 2, { x: 100, y: 80 }, size);
    expect((100 - after.x) / after.scale).toBeCloseTo((100 - before.x) / before.scale);
  });
});

describe("placeChoices", () => {
  const rome = { id: null, name: "Rome", country: "IT", lat: 41.9, lon: 12.5, custom: false, count: 0 };

  it("offers the typed name as an own place unless it already exists", () => {
    expect(placeChoices([rome], " Thuis ", "Thuis").at(-1)).toMatchObject({ name: "Thuis", custom: true, id: null });
    expect(placeChoices([rome], "rome", "rome")).toEqual([rome]);
    expect(placeChoices([rome], "", "")).toEqual([rome]);
  });

  it("waits for the answer to the text that was typed last", () => {
    expect(placeChoices([], "Zermatt", "Zer")).toEqual([]);
  });
});
