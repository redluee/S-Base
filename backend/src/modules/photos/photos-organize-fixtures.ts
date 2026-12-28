import db from "../../db/client";
import { photoAssets } from "../../db/schema";

type NewAsset = typeof photoAssets.$inferInsert;

export function addAsset(userId: number, takenAt: string, extra: Partial<NewAsset> = {}): string {
  const id = crypto.randomUUID();
  db.insert(photoAssets)
    .values({
      id,
      userId,
      sha256: new Bun.CryptoHasher("sha256").update(id).digest("hex"),
      size: 10,
      kind: "image",
      ext: "jpg",
      originalName: `IMG_${id.slice(0, 6)}.jpg`,
      path: `${userId}/${id}.jpg`,
      status: "ready",
      source: "web",
      takenAt,
      takenSource: "exif",
      camera: "Pixel",
      createdAt: new Date().toISOString(),
      ...extra,
    })
    .run();
  return id;
}

export function addSeries(
  userId: number,
  start: string,
  count: number,
  minutes: number,
  extra: Partial<NewAsset> = {},
): string[] {
  const from = Date.parse(`${start}Z`);
  return Array.from({ length: count }, (_, index) =>
    addAsset(userId, new Date(from + index * minutes * 60_000).toISOString().slice(0, 19), extra),
  );
}

export const encodeVector = (values: number[]): string =>
  Buffer.from(new Float32Array(values).buffer).toString("base64");
