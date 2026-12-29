import { and, eq } from "drizzle-orm";
import db, { sqlite } from "../../db/client";
import { photoAssets, photoPlaces } from "../../db/schema";
import type { PhotoMapPlace, PhotoPlace } from "../../types/photos";
import { orNotFound, ValidationError } from "../../utils/errors";
import { countryName } from "./photos-exonyms";
import { fold } from "./photos-fold";
import { nearestCity, searchCities } from "./photos-gazetteer";
import { type Coordinates, coordinatesOf, distanceKm } from "./photos-geo";
import { assetsByIds, VISIBLE } from "./photos-load";

export const CUSTOM_PLACE_KM = 0.15;
const SAME_PLACE_KM = 2;
const SEARCH_LIMIT = 10;

export interface PlaceInput {
  name: string;
  country?: string | null;
  lat?: number | null;
  lon?: number | null;
  custom: boolean;
}

type PlaceRow = typeof photoPlaces.$inferSelect;

const toPlace = (row: PlaceRow, count: number): PhotoPlace & { id: string } => ({
  id: row.id,
  name: row.name,
  country: row.country,
  lat: row.lat,
  lon: row.lon,
  custom: row.custom,
  count,
});

export class PhotosPlaces {
  locate(assetId: string): void {
    const asset = db
      .select({
        userId: photoAssets.userId,
        lat: photoAssets.lat,
        lon: photoAssets.lon,
        placeByUser: photoAssets.placeByUser,
      })
      .from(photoAssets)
      .where(eq(photoAssets.id, assetId))
      .get();
    const point = asset && !asset.placeByUser ? coordinatesOf(asset) : null;
    if (!asset || !point) return;
    const placeId = this.placeFor(asset.userId, point);
    db.update(photoAssets).set({ placeId }).where(eq(photoAssets.id, assetId)).run();
  }

  list(userId: number): PhotoMapPlace[] {
    const counts = this.counts(userId);
    const rows = this.rows(userId).filter((row) => row.custom || counts.has(row.id));
    const covers = sqlite
      .query<{ placeId: string; id: string }, [number]>(
        `SELECT placeId, id FROM (SELECT a.place_id AS placeId, a.id, row_number() OVER (PARTITION BY a.place_id ORDER BY a.favorite DESC, a.taken_at DESC) AS n FROM photo_assets a WHERE a.user_id = ? AND a.place_id IS NOT NULL AND ${VISIBLE}) WHERE n = 1`,
      )
      .all(userId);
    const assets = new Map(
      assetsByIds(
        userId,
        covers.map((cover) => cover.id),
      ).map((asset) => [asset.id, asset]),
    );
    const coverOf = new Map(covers.map((cover) => [cover.placeId, assets.get(cover.id) ?? null]));
    return rows
      .map((row) => ({ ...toPlace(row, counts.get(row.id) ?? 0), cover: coverOf.get(row.id) ?? null }))
      .sort((a, b) => b.count - a.count || a.name.localeCompare(b.name));
  }

  search(userId: number, query: string): PhotoPlace[] {
    const needle = fold(query.trim());
    const counts = this.counts(userId);
    const own = this.rows(userId);
    const matches = own
      .filter((row) => fold(row.name).includes(needle))
      .map((row) => toPlace(row, counts.get(row.id) ?? 0))
      .sort((a, b) => b.count - a.count)
      .slice(0, SEARCH_LIMIT);
    const cities = searchCities(query, SEARCH_LIMIT)
      .filter(
        (city) =>
          !own.some(
            (row) =>
              fold(row.name) === fold(city.name) && coordinatesOf(row) && distanceKm(city, row as Coordinates) < 10,
          ),
      )
      .map((city) => ({
        id: null,
        name: city.name,
        country: countryName(city.country),
        lat: city.lat,
        lon: city.lon,
        custom: false,
        count: 0,
      }));
    return [...matches, ...cities];
  }

  create(userId: number, input: PlaceInput): PhotoPlace {
    const name = this.requireName(input.name);
    const point = coordinatesOf({ lat: input.lat ?? null, lon: input.lon ?? null });
    const country = input.country ?? null;
    const existing = this.rows(userId).find((row) => {
      if (fold(row.name) !== fold(name) || row.custom !== input.custom || row.country !== country) return false;
      const other = coordinatesOf(row);
      return !point || !other || distanceKm(point, other) <= SAME_PLACE_KM;
    });
    if (existing) return toPlace(existing, this.counts(userId).get(existing.id) ?? 0);
    const row: PlaceRow = {
      id: crypto.randomUUID(),
      userId,
      name,
      country,
      lat: point?.lat ?? null,
      lon: point?.lon ?? null,
      custom: input.custom,
    };
    db.insert(photoPlaces).values(row).run();
    this.claimNearby(row);
    return toPlace(row, this.counts(userId).get(row.id) ?? 0);
  }

  update(userId: number, id: string, input: { name?: string; lat?: number | null; lon?: number | null }): PhotoPlace {
    const row = this.owned(userId, id);
    const next = {
      name: input.name === undefined ? row.name : this.requireName(input.name),
      lat: input.lat === undefined ? row.lat : input.lat,
      lon: input.lon === undefined ? row.lon : input.lon,
    };
    db.update(photoPlaces).set(next).where(eq(photoPlaces.id, id)).run();
    this.claimNearby({ ...row, ...next });
    return toPlace({ ...row, ...next }, this.counts(userId).get(id) ?? 0);
  }

  remove(userId: number, id: string): { success: true } {
    this.owned(userId, id);
    const assets = db.select({ id: photoAssets.id }).from(photoAssets).where(eq(photoAssets.placeId, id)).all();
    db.transaction(() => {
      db.update(photoAssets).set({ placeByUser: false }).where(eq(photoAssets.placeId, id)).run();
      db.delete(photoPlaces).where(eq(photoPlaces.id, id)).run();
    });
    for (const asset of assets) this.locate(asset.id);
    return { success: true };
  }

  private placeFor(userId: number, point: Coordinates): string | null {
    let custom: { id: string; km: number } | null = null;
    const rows = this.rows(userId);
    for (const row of rows) {
      const at = row.custom ? coordinatesOf(row) : null;
      if (!at) continue;
      const km = distanceKm(point, at);
      if (km <= CUSTOM_PLACE_KM && (!custom || km < custom.km)) custom = { id: row.id, km };
    }
    if (custom) return custom.id;
    const city = nearestCity(point);
    if (!city) return null;
    const country = countryName(city.country);
    const existing = rows.find(
      (row) =>
        !row.custom &&
        row.name === city.name &&
        row.country === country &&
        (!coordinatesOf(row) || distanceKm(city, row as Coordinates) <= SAME_PLACE_KM),
    );
    if (existing) return existing.id;
    const id = crypto.randomUUID();
    db.insert(photoPlaces)
      .values({ id, userId, name: city.name, country, lat: city.lat, lon: city.lon, custom: false })
      .run();
    return id;
  }

  private claimNearby(place: PlaceRow): void {
    const at = place.custom ? coordinatesOf(place) : null;
    if (!at) return;
    const margin = 0.01;
    const lonMargin = margin / Math.max(0.1, Math.cos((at.lat * Math.PI) / 180));
    const ids = sqlite
      .query<{ id: string; lat: number; lon: number }, [number, number, number, number, number]>(
        "SELECT id, lat, lon FROM photo_assets WHERE user_id = ? AND place_by_user = 0 AND lat BETWEEN ? AND ? AND lon BETWEEN ? AND ?",
      )
      .all(place.userId, at.lat - margin, at.lat + margin, at.lon - lonMargin, at.lon + lonMargin)
      .filter((asset) => distanceKm(at, asset) <= CUSTOM_PLACE_KM);
    db.transaction(() => {
      for (const { id } of ids) db.update(photoAssets).set({ placeId: place.id }).where(eq(photoAssets.id, id)).run();
    });
  }

  private rows(userId: number): PlaceRow[] {
    return db.select().from(photoPlaces).where(eq(photoPlaces.userId, userId)).all();
  }

  private owned(userId: number, id: string): PlaceRow {
    const row = db
      .select()
      .from(photoPlaces)
      .where(and(eq(photoPlaces.id, id), eq(photoPlaces.userId, userId)))
      .get();
    return orNotFound(row, "photos.placeNotFound");
  }

  private requireName(value: string): string {
    const name = value.trim();
    if (!name) throw new ValidationError("photos.nameRequired");
    return name;
  }

  private counts(userId: number): Map<string, number> {
    const rows = sqlite
      .query<{ placeId: string; n: number }, [number]>(
        `SELECT a.place_id AS placeId, count(*) AS n FROM photo_assets a WHERE a.user_id = ? AND a.place_id IS NOT NULL AND ${VISIBLE} GROUP BY a.place_id`,
      )
      .all(userId);
    return new Map(rows.map((row) => [row.placeId, row.n]));
  }
}
