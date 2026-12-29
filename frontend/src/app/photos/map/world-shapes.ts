import { geoMercator, geoPath } from "d3-geo";
import { feature, mesh } from "topojson-client";
import type { GeometryCollection, Topology } from "topojson-specification";
import { WORLD } from "./map-view";

export const projection = geoMercator()
  .scale(WORLD / (2 * Math.PI))
  .translate([WORLD / 2, WORLD / 2]);

export interface WorldShapes {
  land: string;
  borders: string;
}

/** Country outlines, bundled with the app and loaded only when the map opens. */
export async function loadWorld(): Promise<WorldShapes> {
  const atlas = (await import("world-atlas/countries-50m.json")).default as unknown as Topology<{
    countries: GeometryCollection;
    land: GeometryCollection;
  }>;
  const path = geoPath(projection).digits(3);
  return {
    land: path(feature(atlas, atlas.objects.land)) ?? "",
    borders: path(mesh(atlas, atlas.objects.countries, (a, b) => a !== b)) ?? "",
  };
}
