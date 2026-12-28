import { Database } from "bun:sqlite";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { PHOTOS_INDEX_PATH } from "../../db/paths";
import { photoAssets } from "../../db/schema/photos";
import { decodeVector, VectorSet, vectorFromBlob } from "./photos-vectors";

export const IMAGE_MODEL = process.env.PHOTOS_IMAGE_MODEL || "clip-multilingual";
export const FACE_MODEL = process.env.PHOTOS_FACE_MODEL || "buffalo_l";

export interface FaceSuggestion {
  faceId: string;
  personId: string;
  score: number;
}

type Kind = "image" | "face";

export class PhotosIndex {
  private database: Database | null = null;
  private readonly cache = new Map<string, VectorSet>();

  constructor(private readonly path = PHOTOS_INDEX_PATH) {}

  private get store(): Database {
    if (this.database) return this.database;
    const database = new Database(this.path);
    if (this.path !== ":memory:") database.run("PRAGMA journal_mode = WAL");
    database.run("PRAGMA busy_timeout = 5000");
    for (const kind of ["image", "face"]) {
      database.run(
        `CREATE TABLE IF NOT EXISTS ${kind}_vectors (id TEXT PRIMARY KEY, asset_id TEXT NOT NULL, user_id INTEGER NOT NULL, model TEXT NOT NULL, vector BLOB NOT NULL)`,
      );
      database.run(`CREATE INDEX IF NOT EXISTS ${kind}_vectors_user ON ${kind}_vectors (user_id, model)`);
      database.run(`CREATE INDEX IF NOT EXISTS ${kind}_vectors_asset ON ${kind}_vectors (asset_id)`);
    }
    database.run(
      "CREATE TABLE IF NOT EXISTS face_suggestions (face_id TEXT PRIMARY KEY, user_id INTEGER NOT NULL, person_id TEXT NOT NULL, score REAL NOT NULL)",
    );
    database.run("CREATE INDEX IF NOT EXISTS face_suggestions_user ON face_suggestions (user_id, person_id)");
    this.database = database;
    return database;
  }

  private vectors(kind: Kind, userId: number): VectorSet {
    const key = `${kind}:${userId}`;
    const cached = this.cache.get(key);
    if (cached) return cached;
    const set = new VectorSet();
    const rows = this.store
      .query<{ id: string; vector: Uint8Array }, [number, string]>(
        `SELECT id, vector FROM ${kind}_vectors WHERE user_id = ? AND model = ?`,
      )
      .iterate(userId, kind === "image" ? IMAGE_MODEL : FACE_MODEL);
    for (const row of rows) set.set(row.id, vectorFromBlob(row.vector));
    this.cache.set(key, set);
    return set;
  }

  private put(kind: Kind, userId: number, id: string, assetId: string, model: string, vector: Float32Array) {
    this.store.run(`INSERT OR REPLACE INTO ${kind}_vectors VALUES (?, ?, ?, ?, ?)`, [
      id,
      assetId,
      userId,
      model,
      new Uint8Array(vector.buffer, vector.byteOffset, vector.byteLength),
    ]);
    if (model === (kind === "image" ? IMAGE_MODEL : FACE_MODEL)) this.cache.get(`${kind}:${userId}`)?.set(id, vector);
  }

  putImage(assetId: string, embedding: string, model = IMAGE_MODEL): void {
    const vector = decodeVector(embedding);
    const asset = db.select({ userId: photoAssets.userId }).from(photoAssets).where(eq(photoAssets.id, assetId)).get();
    if (vector && asset) this.put("image", asset.userId, assetId, assetId, model, vector);
  }

  images(userId: number): VectorSet {
    return this.vectors("image", userId);
  }

  putFace(userId: number, faceId: string, assetId: string, vector: Float32Array): void {
    this.put("face", userId, faceId, assetId, FACE_MODEL, vector);
  }

  faces(userId: number): VectorSet {
    return this.vectors("face", userId);
  }

  removeFace(faceId: string): void {
    this.store.run("DELETE FROM face_vectors WHERE id = ?", [faceId]);
    this.store.run("DELETE FROM face_suggestions WHERE face_id = ?", [faceId]);
    for (const [key, set] of this.cache) if (key.startsWith("face:")) set.delete(faceId);
  }

  removeAsset(assetId: string): void {
    const faces = this.store
      .query<{ id: string }, [string]>("SELECT id FROM face_vectors WHERE asset_id = ?")
      .all(assetId);
    for (const face of faces) this.removeFace(face.id);
    this.store.run("DELETE FROM image_vectors WHERE asset_id = ?", [assetId]);
    for (const [key, set] of this.cache) if (key.startsWith("image:")) set.delete(assetId);
  }

  suggest(userId: number, suggestion: FaceSuggestion): void {
    this.store.run("INSERT OR REPLACE INTO face_suggestions VALUES (?, ?, ?, ?)", [
      suggestion.faceId,
      userId,
      suggestion.personId,
      suggestion.score,
    ]);
  }

  unsuggest(faceId: string): void {
    this.store.run("DELETE FROM face_suggestions WHERE face_id = ?", [faceId]);
  }

  unsuggestPerson(personId: string): void {
    this.store.run("DELETE FROM face_suggestions WHERE person_id = ?", [personId]);
  }

  suggestions(userId: number): FaceSuggestion[] {
    return this.store
      .query<FaceSuggestion, [number]>(
        "SELECT face_id AS faceId, person_id AS personId, score FROM face_suggestions WHERE user_id = ?",
      )
      .all(userId);
  }
}
