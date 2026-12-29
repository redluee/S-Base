import { and, desc, eq, inArray, isNotNull, ne, or, type SQL, sql } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoEvents, photoPeople, photoPlaces } from "../../db/schema";
import { PHOTO_PAGE_MAX } from "../../shared/photos";
import { today } from "../../shared/dates";
import type { PhotoSearchResult } from "../../types/photos";
import { type EmbedText, workerEmbedder } from "./photos-embed";
import { englishCountryName } from "./photos-exonyms";
import { fold } from "./photos-fold";
import type { PhotosIndex } from "./photos-index";
import { assetsByIds } from "./photos-load";
import { type ParsedQuery, parseQuery, type SearchVocabulary } from "./photos-query";
import { visibleAssets } from "./photos-records";

export const SEARCH_DEFAULT_LIMIT = 100;
export const SEARCH_MIN_SCORE = 0.15;
export const SEARCH_RELATIVE_CUTOFF = 0.82;

export class PhotosSearch {
  constructor(
    readonly index: PhotosIndex,
    public embed: EmbedText = workerEmbedder(),
  ) {}

  async search(userId: number, q: string, limit = SEARCH_DEFAULT_LIMIT): Promise<PhotoSearchResult> {
    const parsed = parseQuery(q, this.vocabulary(userId), Number(today().slice(0, 4)));
    const max = Math.min(limit, PHOTO_PAGE_MAX);
    const nothing = parsed.chips.length === 0;
    const filtered = nothing ? undefined : this.condition(userId, parsed);
    if (parsed.rest.length === 0) {
      const ids = nothing ? [] : this.newest(filtered, max);
      return { assets: assetsByIds(userId, ids), chips: parsed.chips, semantic: true };
    }
    const ranked = await this.rank(userId, parsed, filtered, max);
    const ids = ranked ?? this.matchText(parsed, filtered, max);
    return { assets: assetsByIds(userId, ids), chips: parsed.chips, semantic: ranked !== null };
  }

  private async rank(userId: number, parsed: ParsedQuery, where: SQL | undefined, limit: number) {
    const images = this.index.images(userId);
    if (images.size === 0) return null;
    const query = await this.embed(parsed.rest.join(" "));
    if (!query) return null;
    const allowed = new Set(
      db
        .select({ id: photoAssets.id })
        .from(photoAssets)
        .where(and(visibleAssets(userId), where))
        .all()
        .map((row) => row.id),
    );
    const scores: [string, number][] = [];
    let top = 0;
    images.scan(query, SEARCH_MIN_SCORE, (id, score) => {
      if (!allowed.has(id)) return;
      scores.push([id, score]);
      if (score > top) top = score;
    });
    return scores
      .filter(([, score]) => score >= top * SEARCH_RELATIVE_CUTOFF)
      .sort((a, b) => b[1] - a[1])
      .slice(0, limit)
      .map(([id]) => id);
  }

  private matchText(parsed: ParsedQuery, where: SQL | undefined, limit: number): string[] {
    const terms = parsed.rest.map(fold).map((term) => {
      const stem = term.length > 4 ? term.replace(/(en|s)$/, "") : term;
      const pattern = `%${stem}%`;
      return or(
        sql`lower(${photoAssets.originalName}) LIKE ${pattern}`,
        sql`lower(${photoAssets.labels}) LIKE ${pattern}`,
      );
    });
    return this.newest(and(where, ...terms), limit);
  }

  private newest(where: SQL | undefined, limit: number): string[] {
    return db
      .select({ id: photoAssets.id })
      .from(photoAssets)
      .where(where)
      .orderBy(desc(photoAssets.takenAt), desc(photoAssets.id))
      .limit(limit)
      .all()
      .map((row) => row.id);
  }

  private condition(userId: number, parsed: ParsedQuery): SQL | undefined {
    const day = sql`substr(${photoAssets.takenAt}, 6, 5)`;
    const locations = [
      parsed.placeIds.length ? inArray(photoAssets.placeId, parsed.placeIds) : undefined,
      parsed.eventIds.length ? inArray(photoAssets.eventId, parsed.eventIds) : undefined,
    ].filter((part) => part !== undefined);
    return and(
      visibleAssets(userId),
      parsed.kind ? eq(photoAssets.kind, parsed.kind) : undefined,
      parsed.favorite ? eq(photoAssets.favorite, true) : undefined,
      locations.length ? or(...locations) : undefined,
      parsed.date.years.length
        ? or(...parsed.date.years.map((year) => sql`substr(${photoAssets.takenAt}, 1, 4) = ${String(year)}`))
        : undefined,
      parsed.date.ranges.length
        ? or(...parsed.date.ranges.map(([from, to]) => sql`${day} BETWEEN ${from} AND ${to}`))
        : undefined,
      ...parsed.colors.map(
        (color) => sql`EXISTS (SELECT 1 FROM json_each(${photoAssets.colors}) WHERE value = ${color})`,
      ),
      ...parsed.personIds.map(
        (personId) =>
          sql`EXISTS (SELECT 1 FROM photo_faces WHERE photo_faces.asset_id = ${photoAssets.id} AND photo_faces.person_id = ${personId})`,
      ),
    );
  }

  private vocabulary(userId: number): SearchVocabulary {
    const people = db
      .select({ id: photoPeople.id, name: photoPeople.name })
      .from(photoPeople)
      .where(and(eq(photoPeople.userId, userId), isNotNull(photoPeople.name)))
      .all();
    const places = db.select().from(photoPlaces).where(eq(photoPlaces.userId, userId)).all();
    const events = db
      .select({ id: photoEvents.id, title: photoEvents.title })
      .from(photoEvents)
      .where(and(eq(photoEvents.userId, userId), ne(photoEvents.status, "dismissed"), ne(photoEvents.title, "")))
      .all();
    const countries = new Map<string, string[]>();
    for (const place of places) {
      if (place.country) countries.set(place.country, [...(countries.get(place.country) ?? []), place.id]);
    }
    return {
      people: people.map(({ id, name }) => ({
        id,
        label: name ?? "",
        names: [name ?? "", (name ?? "").split(" ")[0]],
      })),
      places: [
        ...places.map(({ id, name }) => ({ id, label: name, names: [name] })),
        ...[...countries].flatMap(([country, ids]) => {
          const names = [country, englishCountryName(country) ?? country];
          return ids.map((id) => ({ id, label: country, names }));
        }),
      ],
      events: events.map(({ id, title }) => ({ id, label: title, names: [title, ...title.split(",")] })),
    };
  }
}
