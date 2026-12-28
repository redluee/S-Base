import { and, eq } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoEvents, photoFaces, photoPeople, photoPlaces } from "../../db/schema";
import { type PhotoColor, type PhotoVariant, photoExtension } from "../../shared/photos";
import type { PhotoAssetRow, PhotoDetail, PhotoFaceBox } from "../../types/photos";
import { NotFoundError, orNotFound, ValidationError } from "../../utils/errors";
import { fileResponse } from "../../utils/file-response";
import { ownedAsset, ownedAssets, refreshEvents, toAsset, withLivePartners } from "./photos-records";
import type { PhotosStorage } from "./photos-storage";
import { isWallClock } from "./photos-uploads-dates";

export type PhotoEditAction = "favorite" | "unfavorite" | "moveToEvent" | "setPlace";

const DERIVED_CACHE = "private, max-age=31536000, immutable";
const ORIGINAL_CACHE = "private, max-age=3600";

export class PhotosAssets {
  constructor(
    readonly storage: PhotosStorage,
    private readonly moved: (assetId: string) => void = () => {},
  ) {}

  owned(userId: number, id: string): PhotoAssetRow {
    return ownedAsset(userId, id);
  }

  detail(userId: number, id: string): PhotoDetail {
    const row = ownedAsset(userId, id);
    const place = row.placeId ? db.select().from(photoPlaces).where(eq(photoPlaces.id, row.placeId)).get() : null;
    const event = row.eventId ? db.select().from(photoEvents).where(eq(photoEvents.id, row.eventId)).get() : null;
    return {
      ...toAsset(row, place?.name),
      size: row.size,
      camera: row.camera,
      lat: row.lat,
      lon: row.lon,
      source: row.source,
      folder: row.folder,
      colors: row.colors as PhotoColor[],
      labels: row.labels,
      faces: this.faceBoxes(row.id),
      event: event && event.status !== "dismissed" ? { id: event.id, title: event.title } : null,
    };
  }

  update(userId: number, id: string, input: { takenAt?: string; favorite?: boolean }): PhotoDetail {
    const row = ownedAsset(userId, id);
    if (input.takenAt !== undefined && !isWallClock(input.takenAt)) {
      throw new ValidationError("photos.invalidDate");
    }
    const changes = {
      ...(input.takenAt !== undefined ? { takenAt: input.takenAt, takenSource: "manual" as const } : {}),
      ...(input.favorite !== undefined ? { favorite: input.favorite } : {}),
    };
    if (Object.keys(changes).length > 0) {
      db.update(photoAssets).set(changes).where(eq(photoAssets.id, row.id)).run();
      refreshEvents([row.eventId]);
      if (changes.takenAt) this.moved(row.id);
    }
    return this.detail(userId, id);
  }

  bulk(
    userId: number,
    input: { ids: string[]; action: PhotoEditAction; eventId?: string | null; placeId?: string | null },
  ): { count: number } {
    const rows = ownedAssets(userId, input.ids);
    const changes = this.changesFor(userId, input);
    const targets = withLivePartners(rows);
    db.transaction(() => {
      for (const row of targets) db.update(photoAssets).set(changes).where(eq(photoAssets.id, row.id)).run();
    });
    if (input.action === "moveToEvent") {
      refreshEvents([...targets.map((row) => row.eventId), input.eventId ?? null]);
    }
    return { count: rows.length };
  }

  async fileResponse(asset: PhotoAssetRow, variant: PhotoVariant, request: Request, download: boolean) {
    const { path, name, derived } = await this.resolve(asset, variant);
    return fileResponse(Bun.file(path), request, {
      name,
      download,
      cacheControl: derived ? DERIVED_CACHE : ORIGINAL_CACHE,
    });
  }

  private async resolve(asset: PhotoAssetRow, variant: PhotoVariant) {
    const stem = asset.originalName.replace(/\.[^.]*$/, "");
    const candidates: { path: string; derived: boolean }[] = [];
    if (variant === "live" && asset.liveVideoId) {
      const partner = db.select().from(photoAssets).where(eq(photoAssets.id, asset.liveVideoId)).get();
      if (partner && partner.userId === asset.userId) {
        candidates.push({ path: this.storage.variantPath(partner, "video"), derived: true });
        candidates.push({ path: this.storage.originalPath(partner), derived: false });
      }
    } else {
      candidates.push({ path: this.storage.variantPath(asset, variant), derived: variant !== "original" });
    }
    for (const { path, derived } of candidates) {
      if (!(await Bun.file(path).exists())) continue;
      const name = variant === "original" ? asset.originalName : `${stem}.${photoExtension(path)}`;
      return { path, derived, name };
    }
    throw new NotFoundError("photos.fileNotFound");
  }

  private changesFor(
    userId: number,
    input: { action: PhotoEditAction; eventId?: string | null; placeId?: string | null },
  ) {
    if (input.action === "favorite") return { favorite: true };
    if (input.action === "unfavorite") return { favorite: false };
    if (input.action === "moveToEvent") {
      const { eventId } = input;
      if (eventId === undefined) throw new ValidationError("common.invalidRequest");
      if (eventId !== null) {
        const event = db
          .select({ id: photoEvents.id })
          .from(photoEvents)
          .where(and(eq(photoEvents.id, eventId), eq(photoEvents.userId, userId)))
          .get();
        orNotFound(event, "photos.eventNotFound");
      }
      return { eventId, eventByUser: true };
    }
    const { placeId } = input;
    if (placeId === undefined) throw new ValidationError("common.invalidRequest");
    if (placeId !== null) {
      const place = db
        .select({ id: photoPlaces.id })
        .from(photoPlaces)
        .where(and(eq(photoPlaces.id, placeId), eq(photoPlaces.userId, userId)))
        .get();
      orNotFound(place, "photos.placeNotFound");
    }
    return { placeId, placeByUser: true };
  }

  private faceBoxes(assetId: string): PhotoFaceBox[] {
    return db
      .select({ face: photoFaces, person: photoPeople })
      .from(photoFaces)
      .leftJoin(photoPeople, eq(photoPeople.id, photoFaces.personId))
      .where(eq(photoFaces.assetId, assetId))
      .all()
      .map(({ face, person }) => ({
        id: face.id,
        person: person ? { id: person.id, name: person.name, faceId: person.coverFaceId } : null,
        confirmed: face.assignment === "confirmed",
        x: face.x,
        y: face.y,
        w: face.w,
        h: face.h,
      }));
  }
}
