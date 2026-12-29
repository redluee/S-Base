import { and, eq, inArray } from "drizzle-orm";
import db, { sqlite } from "../../db/client";
import { photoFaceRejections, photoFaces, photoPeople } from "../../db/schema";
import type { PhotoFaceReviews, PhotoPerson } from "../../types/photos";
import { ConflictError, orNotFound, ValidationError } from "../../utils/errors";
import {
  assignFace,
  createPerson,
  dropEmptyPeople,
  type FaceRecord,
  faceRecord,
  faceRecords,
  memberFaces,
  referenceFaces,
  reject,
} from "./photos-face-records";
import type { PhotosFaces } from "./photos-faces";
import { fold } from "./photos-fold";
import { VISIBLE } from "./photos-load";
import { dot, FACE_AUTO, FACE_CONFIRM_CLUSTER, FACE_REVIEW, FACE_MIN_CLUSTER_QUALITY } from "./photos-match";

export const PERSON_MIN_FACES = 3;
export const REVIEW_BATCH = 8;

export class PhotosPeople {
  constructor(readonly faces: PhotosFaces) {}

  list(userId: number, hidden = false): PhotoPerson[] {
    return this.all(userId).filter(
      (person) => (hidden || !person.hidden) && (person.name !== null || person.count >= PERSON_MIN_FACES),
    );
  }

  update(userId: number, id: string, patch: { name?: string; hidden?: boolean; coverFaceId?: string }): PhotoPerson {
    const person = this.owned(userId, id);
    if (patch.coverFaceId !== undefined) {
      const face = faceRecord(userId, patch.coverFaceId);
      orNotFound(face?.personId === id ? face : null, "photos.faceNotFound");
    }
    const name = patch.name === undefined ? undefined : patch.name.trim();
    if (name === "") throw new ValidationError("photos.nameRequired");
    const changes = {
      ...(name !== undefined ? { name } : {}),
      ...(patch.hidden !== undefined ? { hidden: patch.hidden } : {}),
      ...(patch.coverFaceId !== undefined ? { coverFaceId: patch.coverFaceId } : {}),
    };
    if (Object.keys(changes).length > 0) db.update(photoPeople).set(changes).where(eq(photoPeople.id, id)).run();
    if (patch.coverFaceId !== undefined) assignFace(patch.coverFaceId, id, "confirmed");
    if (name !== undefined && person.name === null) this.confirmCluster(userId, id);
    if (name !== undefined || patch.coverFaceId !== undefined) this.faces.matcher.rematch(userId, [id]);
    return this.get(userId, id);
  }

  merge(userId: number, id: string, otherId: string): PhotoPerson {
    if (id === otherId) throw new ValidationError("photos.mergeSamePerson");
    const target = this.owned(userId, id);
    const other = this.owned(userId, otherId);
    db.transaction(() => {
      const rejections = db
        .select({ faceId: photoFaceRejections.faceId })
        .from(photoFaceRejections)
        .where(eq(photoFaceRejections.personId, otherId))
        .all();
      for (const { faceId } of rejections) reject(faceId, id);
      db.update(photoFaces).set({ personId: id }).where(eq(photoFaces.personId, otherId)).run();
      const members = memberFaces(id);
      db.delete(photoFaceRejections)
        .where(and(eq(photoFaceRejections.personId, id), inArray(photoFaceRejections.faceId, members)))
        .run();
      this.separateSameAsset(userId, members);
      db.delete(photoPeople).where(eq(photoPeople.id, otherId)).run();
      if (!target.name && other.name) {
        db.update(photoPeople).set({ name: other.name }).where(eq(photoPeople.id, id)).run();
      }
    });
    this.faces.index.unsuggestPerson(otherId);
    this.faces.matcher.rematch(userId, [id]);
    return this.get(userId, id);
  }

  review(userId: number, skip: string[] = []): PhotoFaceReviews {
    const skipped = new Set(skip);
    const people = new Map(this.all(userId).map((person) => [person.id, person]));
    const pending = this.faces.index.suggestions(userId).filter((item) => !skipped.has(item.faceId));
    const open = new Map(
      faceRecords(
        userId,
        pending.map((item) => item.faceId),
      )
        .filter((face) => face.assignment === "none")
        .map((face) => [face.id, face]),
    );
    const middle = (FACE_AUTO + FACE_REVIEW) / 2;
    const questions = pending
      .flatMap((item) => {
        const person = people.get(item.personId);
        const face = open.get(item.faceId);
        return person?.name && !person.hidden && face ? [{ ...item, person, face }] : [];
      })
      .sort(
        (a, b) =>
          b.person.count - a.person.count ||
          a.person.id.localeCompare(b.person.id) ||
          Math.abs(a.score - middle) - Math.abs(b.score - middle),
      );
    const takenAt = sqlite.query<{ takenAt: string }, [string]>(
      "SELECT taken_at AS takenAt FROM photo_assets WHERE id = ?",
    );
    return {
      questions: questions.slice(0, REVIEW_BATCH).map(({ face, person }) => ({
        face: { id: face.id, assetId: face.assetId, takenAt: takenAt.get(face.assetId)?.takenAt ?? "" },
        person,
      })),
      remaining: questions.length,
    };
  }

  answer(userId: number, faceId: string, personId: string, same: boolean): { success: true } {
    const face = this.ownedFace(userId, faceId);
    this.owned(userId, personId);
    if (same) {
      this.confirm(face, personId);
    } else {
      reject(faceId, personId);
      this.faces.index.unsuggest(faceId);
      if (face.personId === personId) assignFace(faceId, null, "none");
      const current = faceRecord(userId, faceId);
      if (current && !current.personId) this.faces.matcher.place(current);
      this.cleanup(userId, [personId]);
    }
    this.faces.matcher.rematch(userId, [personId]);
    return { success: true };
  }

  assign(userId: number, faceId: string, input: { personId?: string | null; name?: string }): { success: true } {
    const face = this.ownedFace(userId, faceId);
    const name = input.name?.trim();
    let target: string | null = null;
    if (input.personId) {
      target = this.owned(userId, input.personId).id;
    } else if (name) {
      const existing = this.all(userId).find((person) => person.name && fold(person.name) === fold(name));
      target = existing?.id ?? createPerson(userId, name);
    } else if (input.personId !== null) {
      throw new ValidationError("common.invalidRequest");
    }
    if (target) {
      this.confirm(face, target);
    } else {
      if (face.personId) reject(faceId, face.personId);
      assignFace(faceId, null, "none");
      this.faces.index.unsuggest(faceId);
      this.cleanup(userId, [face.personId]);
    }
    const changed = [target, face.personId].filter((id): id is string => !!id);
    this.faces.matcher.rematch(userId, changed);
    return { success: true };
  }

  get(userId: number, id: string): PhotoPerson {
    return orNotFound(
      this.all(userId).find((person) => person.id === id),
      "photos.personNotFound",
    );
  }

  private confirm(face: FaceRecord, personId: string): void {
    const others = faceRecords(face.userId, memberFaces(personId)).filter(
      (other) => other.assetId === face.assetId && other.id !== face.id,
    );
    if (others.some((other) => other.assignment === "confirmed")) {
      throw new ConflictError("photos.personAlreadyInPhoto");
    }
    for (const other of others) assignFace(other.id, null, "none");
    db.delete(photoFaceRejections)
      .where(and(eq(photoFaceRejections.faceId, face.id), eq(photoFaceRejections.personId, personId)))
      .run();
    assignFace(face.id, personId, "confirmed");
    this.faces.index.unsuggest(face.id);
    if (face.personId !== personId) this.cleanup(face.userId, [face.personId]);
  }

  private confirmCluster(userId: number, personId: string): void {
    const members = faceRecords(userId, memberFaces(personId)).sort((a, b) => b.quality - a.quality);
    const vectors = this.faces.index.faces(userId);
    const anchorId = referenceFaces(personId)[0] ?? members[0]?.id;
    const anchor = anchorId ? vectors.get(anchorId) : null;
    if (!anchor) return;
    for (const member of members) {
      const vector = vectors.get(member.id);
      const clear = member.quality >= FACE_MIN_CLUSTER_QUALITY && vector && dot(anchor, vector) >= FACE_CONFIRM_CLUSTER;
      if (member.id === anchorId || clear) assignFace(member.id, personId, "confirmed");
    }
  }

  private separateSameAsset(userId: number, faceIds: string[]): void {
    const rows = faceRecords(userId, faceIds).sort(
      (a, b) => Number(b.assignment === "confirmed") - Number(a.assignment === "confirmed") || b.quality - a.quality,
    );
    const seen = new Set<string>();
    for (const row of rows) {
      if (seen.has(row.assetId)) assignFace(row.id, null, "none");
      else seen.add(row.assetId);
    }
  }

  private cleanup(userId: number, personIds: (string | null)[]): void {
    for (const id of dropEmptyPeople(userId, personIds)) this.faces.index.unsuggestPerson(id);
  }

  private ownedFace(userId: number, faceId: string): FaceRecord {
    return orNotFound(faceRecord(userId, faceId), "photos.faceNotFound");
  }

  private owned(userId: number, id: string) {
    const row = db
      .select()
      .from(photoPeople)
      .where(and(eq(photoPeople.id, id), eq(photoPeople.userId, userId)))
      .get();
    return orNotFound(row, "photos.personNotFound");
  }

  private all(userId: number): PhotoPerson[] {
    return sqlite
      .query<{ id: string; name: string | null; faceId: string | null; hidden: number; count: number }, [number]>(
        `SELECT p.id, p.name, p.hidden, coalesce((SELECT c.id FROM photo_faces c WHERE c.id = p.cover_face_id AND c.person_id = p.id), (SELECT b.id FROM photo_faces b WHERE b.person_id = p.id ORDER BY b.assignment = 'confirmed' DESC, b.quality DESC LIMIT 1)) AS faceId, count(DISTINCT a.id) AS count FROM photo_people p LEFT JOIN photo_faces f ON f.person_id = p.id LEFT JOIN photo_assets a ON a.id = f.asset_id AND ${VISIBLE} WHERE p.user_id = ? GROUP BY p.id ORDER BY count DESC, p.name`,
      )
      .all(userId)
      .map((row) => ({ ...row, hidden: row.hidden === 1 }));
  }
}
