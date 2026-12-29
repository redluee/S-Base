import { dutchCityName } from "./photos-exonyms";
import { fold } from "./photos-fold";
import { type Coordinates, distanceKm } from "./photos-geo";

export interface City {
  name: string;
  country: string;
  lat: number;
  lon: number;
  population: number;
}

interface RawCity {
  name: string;
  country: string;
  featureCode: string;
  population: number;
  loc: { coordinates: number[] };
}

const CELL_DEGREES = 0.5;
export const CITY_MAX_KM = 50;

let cities: City[] | null = null;
let grid: Map<string, City[]> | null = null;
let folded: { city: City; keys: string[] }[] | null = null;

const cellKey = (row: number, column: number) => `${row}:${column}`;

function load(): City[] {
  if (cities) return cities;
  const raw: RawCity[] = require("all-the-cities");
  cities = raw
    .filter((city) => city.featureCode !== "PPLX")
    .map((city) => ({
      name: dutchCityName(city.country, city.name),
      country: city.country,
      lon: city.loc.coordinates[0],
      lat: city.loc.coordinates[1],
      population: city.population,
    }));
  return cities;
}

function cells(): Map<string, City[]> {
  if (grid) return grid;
  grid = new Map();
  for (const city of load()) {
    const key = cellKey(Math.floor(city.lat / CELL_DEGREES), Math.floor(city.lon / CELL_DEGREES));
    const list = grid.get(key);
    if (list) list.push(city);
    else grid.set(key, [city]);
  }
  return grid;
}

const sizeBonusKm = (population: number) => Math.min(8, Math.max(0, (Math.log10(population || 1) - 3) * 3));

export function nearestCity(point: Coordinates): City | null {
  const index = cells();
  const row = Math.floor(point.lat / CELL_DEGREES);
  const column = Math.floor(point.lon / CELL_DEGREES);
  const kmPerColumn = Math.max(1, 111 * CELL_DEGREES * Math.cos((point.lat * Math.PI) / 180));
  const columnReach = Math.min(12, Math.ceil(CITY_MAX_KM / kmPerColumn));
  let best: City | null = null;
  let bestScore = Number.POSITIVE_INFINITY;
  for (let r = row - 1; r <= row + 1; r++) {
    for (let c = column - columnReach; c <= column + columnReach; c++) {
      for (const city of index.get(cellKey(r, c)) ?? []) {
        const km = distanceKm(point, city);
        if (km > CITY_MAX_KM) continue;
        const score = km - sizeBonusKm(city.population);
        if (score < bestScore) {
          best = city;
          bestScore = score;
        }
      }
    }
  }
  return best;
}

export function searchCities(query: string, limit: number): City[] {
  const needle = fold(query.trim());
  if (needle.length < 2) return [];
  folded ??= load()
    .map((city) => ({ city, keys: [fold(city.name)] }))
    .sort((a, b) => b.city.population - a.city.population);
  const starts: City[] = [];
  const contains: City[] = [];
  for (const { city, keys } of folded) {
    if (keys.some((key) => key.startsWith(needle))) starts.push(city);
    else if (contains.length < limit && keys.some((key) => key.includes(needle))) contains.push(city);
    if (starts.length >= limit) break;
  }
  return [...starts, ...contains].slice(0, limit);
}
