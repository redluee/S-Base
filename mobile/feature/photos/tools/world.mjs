// Writes src/main/assets/photos/world.bin from the world-atlas package: `node tools/world.mjs` (after `bun install`).
// Mercator in a square of 1000 by 1000 (as in map-view.ts), in steps of 1/1000. First the land: the number of
// polygons, per polygon its number of rings. Then the borders: the number of lines. A ring or line is its number of
// points followed by x and y steps. Everything is a zigzag varint.
import { readFileSync, writeFileSync } from "node:fs";
import { createRequire } from "node:module";

const require = createRequire(new URL("../../../../package.json", import.meta.url));
const { feature, mesh } = require("topojson-client");
const atlas = JSON.parse(readFileSync(require.resolve("world-atlas/countries-50m.json"), "utf8"));
const LIMIT = 85.05112878;
const point = ([lon, lat]) => {
  const angle = (Math.max(-LIMIT, Math.min(LIMIT, lat)) * Math.PI) / 180;
  const y = (1 - Math.log(Math.tan(angle) + 1 / Math.cos(angle)) / Math.PI) / 2;
  return [Math.round(((lon + 180) / 360) * 1e6), Math.round(y * 1e6)];
};
const bytes = [];
const write = (value) => {
  let rest = value < 0 ? -value * 2 - 1 : value * 2;
  while (rest > 127) {
    bytes.push((rest % 128) + 128);
    rest = Math.floor(rest / 128);
  }
  bytes.push(rest);
};
const writeLines = (lines) => {
  const clean = lines.map((line) => line.map(point).filter((at, i, all) => !i || at[0] !== all[i - 1][0] || at[1] !== all[i - 1][1]));
  write(clean.length);
  for (const line of clean) {
    write(line.length);
    let [x, y] = [0, 0];
    for (const at of line) {
      write(at[0] - x);
      write(at[1] - y);
      [x, y] = at;
    }
  }
};
const land = feature(atlas, atlas.objects.land);
const shapes = land.type === "FeatureCollection" ? land.features.map((entry) => entry.geometry) : [land.geometry];
const polygons = shapes.flatMap((shape) => (shape.type === "Polygon" ? [shape.coordinates] : shape.coordinates));
write(polygons.length);
for (const rings of polygons) writeLines(rings);
writeLines(mesh(atlas, atlas.objects.countries, (a, b) => a !== b).coordinates);
writeFileSync(new URL("../src/main/assets/photos/world.bin", import.meta.url), Buffer.from(bytes));
console.log(bytes.length);
