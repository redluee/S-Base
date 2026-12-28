import { and, desc, eq, inArray } from "drizzle-orm";
import db, { sqlite } from "../../db/client";
import { photoFaceRejections, photoFaces, photoPeople } from "../../db/schema";
import { chunks } from "./photos-load";
import { nowIso } from "./photos-records";

export interface FaceRecord {
  id: string;
  assetId: string;
  userId: number;
  personId: string | null;
  assignment: "none" | "auto" | "confirmed";
  quality: number;
  personName: string | null;
}

const SELECT =
  "SELECT f.id, f.asset_id AS assetId, a.user_id AS userId, f.person_id AS personId, f.assignment, f.quality, p.name AS personName FROM photo_faces f JOIN photo_assets a ON a.id = f.asset_id LEFT JOIN photo_people p ON p.id = f.person_id";

export function faceRecords(userId: number, ids: string[]): FaceRecord[] {
  return chunks(ids).flatMap((part) =>
    sqlite
      .query<FaceRecord, [string, number]>(`${SELECT} WHERE f.id IN (SELECT value FROM json_each(?)) AND a.user_id = ?`)
      .all(JSON.stringify(part), userId),
  );
}

export function faceRecord(userId: number, id: string): FaceRecord | undefined {
  return faceRecords(userId, [id])[0];
}

export function openFaces(userId: number): FaceRecord[] {
  return sqlite
    .query<FaceRecord, [number]>(
      `${SELECT} WHERE a.user_id = ? AND f.assignment != 'confirmed' AND p.name IS NULL ORDER BY f.quality DESC`,
    )
    .all(userId);
}

export function referenceFaces(personId: string): string[] {
  return db
    .select({ id: photoFaces.id })
    .from(photoFaces)
    .where(and(eq(photoFaces.personId, personId), eq(photoFaces.assignment, "confirmed")))
    .orderBy(desc(photoFaces.quality))
    .all()
    .map((face) => face.id);
}

export function memberFaces(personId: string): string[] {
  return db
    .select({ id: photoFaces.id })
    .from(photoFaces)
    .where(eq(photoFaces.personId, personId))
    .all()
    .map((face) => face.id);
}

export function peopleInAsset(assetId: string, exceptFaceId: string): Set<string> {
  return new Set(
    db
      .select({ id: photoFaces.id, personId: photoFaces.personId })
      .from(photoFaces)
      .where(eq(photoFaces.assetId, assetId))
      .all()
      .flatMap((face) => (face.personId && face.id !== exceptFaceId ? [face.personId] : [])),
  );
}

export function rejectedPeople(faceId: string): Set<string> {
  return new Set(
    db
      .select({ personId: photoFaceRejections.personId })
      .from(photoFaceRejections)
      .where(eq(photoFaceRejections.faceId, faceId))
      .all()
      .map((row) => row.personId),
  );
}

export function reject(faceId: string, personId: string): void {
  db.insert(photoFaceRejections).values({ faceId, personId }).onConflictDoNothing().run();
}

export function assignFace(faceId: string, personId: string | null, assignment: FaceRecord["assignment"]): void {
  db.update(photoFaces).set({ personId, assignment }).where(eq(photoFaces.id, faceId)).run();
}

export function createPerson(userId: number, name: string | null): string {
  const id = crypto.randomUUID();
  db.insert(photoPeople).values({ id, userId, name, createdAt: nowIso() }).run();
  return id;
}

export function dropEmptyPeople(userId: number, personIds: Iterable<string | null>): string[] {
  const ids = [...new Set(personIds)].filter((id): id is string => !!id);
  if (ids.length === 0) return [];
  const used = new Set(
    db
      .select({ personId: photoFaces.personId })
      .from(photoFaces)
      .where(inArray(photoFaces.personId, ids))
      .all()
      .map((row) => row.personId),
  );
  const empty = ids.filter((id) => !used.has(id));
  if (empty.length === 0) return [];
  const removed = db
    .delete(photoPeople)
    .where(and(eq(photoPeople.userId, userId), inArray(photoPeople.id, empty)))
    .returning({ id: photoPeople.id, name: photoPeople.name })
    .all();
  return removed.map((person) => person.id);
}
