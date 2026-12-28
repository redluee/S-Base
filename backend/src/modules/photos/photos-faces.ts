import { existsSync, renameSync, rmSync } from "node:fs";
import { join } from "node:path";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoFaces } from "../../db/schema";
import type { PhotoFacesResult } from "../../types/photos";
import { NotFoundError, orNotFound } from "../../utils/errors";
import { dropEmptyPeople, faceRecord, faceRecords } from "./photos-face-records";
import type { PhotosIndex } from "./photos-index";
import { FACE_SAME_BOX, overlap } from "./photos-match";
import { PhotosMatcher } from "./photos-matcher";
import type { PhotosStorage } from "./photos-storage";
import { decodeVector } from "./photos-vectors";

type Found = PhotoFacesResult["faces"][number];
type FaceRow = typeof photoFaces.$inferSelect;

export class PhotosFaces {
  readonly matcher: PhotosMatcher;

  constructor(
    readonly index: PhotosIndex,
    readonly storage: PhotosStorage,
  ) {
    this.matcher = new PhotosMatcher(index);
  }

  store(assetId: string, faces: Found[]): void {
    const asset = db.select({ userId: photoAssets.userId }).from(photoAssets).where(eq(photoAssets.id, assetId)).get();
    if (!asset) return;
    const old = db.select().from(photoFaces).where(eq(photoFaces.assetId, assetId)).all();
    const unmatched = new Set(old);
    const stored: string[] = [];
    faces.forEach((found, index) => {
      const vector = decodeVector(found.embedding);
      if (!vector) return;
      const previous = this.sameBox(found, unmatched);
      if (previous) unmatched.delete(previous);
      const id = previous?.id ?? crypto.randomUUID();
      const values = {
        x: found.x,
        y: found.y,
        w: found.w,
        h: found.h,
        score: found.score,
        quality: found.quality,
      };
      if (previous) {
        const keep = previous.assignment === "confirmed";
        db.update(photoFaces)
          .set({ ...values, ...(keep ? {} : { personId: null, assignment: "none" as const }) })
          .where(eq(photoFaces.id, id))
          .run();
      } else
        db.insert(photoFaces)
          .values({ id, assetId, ...values })
          .run();
      this.index.putFace(asset.userId, id, assetId, vector);
      this.renameCrop(assetId, index, id);
      stored.push(id);
    });
    for (const face of unmatched) {
      if (face.assignment === "confirmed") continue;
      db.delete(photoFaces).where(eq(photoFaces.id, face.id)).run();
      this.index.removeFace(face.id);
      rmSync(this.storage.facePath(assetId, face.id), { force: true });
    }
    const records = faceRecords(asset.userId, stored).sort((a, b) => b.quality - a.quality);
    for (const record of records) {
      const current = faceRecord(asset.userId, record.id);
      if (current && !current.personId) this.matcher.place(current);
    }
    for (const id of dropEmptyPeople(
      asset.userId,
      old.map((face) => face.personId),
    )) {
      this.index.unsuggestPerson(id);
    }
  }

  image(userId: number, faceId: string): Bun.BunFile {
    const face = orNotFound(faceRecord(userId, faceId), "photos.faceNotFound");
    const path = this.storage.facePath(face.assetId, face.id);
    if (!existsSync(path)) throw new NotFoundError("photos.fileNotFound");
    return Bun.file(path);
  }

  private sameBox(found: Found, candidates: Set<FaceRow>): FaceRow | undefined {
    let best: { face: FaceRow; score: number } | undefined;
    for (const face of candidates) {
      const score = overlap(found, face);
      if (score >= FACE_SAME_BOX && (!best || score > best.score)) best = { face, score };
    }
    return best?.face;
  }

  private renameCrop(assetId: string, index: number, faceId: string): void {
    const from = join(this.storage.derivedDir(assetId), `face_${index}.webp`);
    if (existsSync(from)) renameSync(from, this.storage.facePath(assetId, faceId));
  }
}
