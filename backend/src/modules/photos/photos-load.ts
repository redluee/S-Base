import { and, inArray } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets } from "../../db/schema";
import type { PhotoAsset } from "../../types/photos";
import { toAssets, visibleAssets } from "./photos-records";

const CHUNK = 500;

export function chunks<T>(values: T[], size = CHUNK): T[][] {
  return Array.from({ length: Math.ceil(values.length / size) }, (_, at) => values.slice(at * size, (at + 1) * size));
}

export function assetsByIds(userId: number, ids: string[]): PhotoAsset[] {
  const rows = chunks(ids).flatMap((part) =>
    db
      .select()
      .from(photoAssets)
      .where(and(visibleAssets(userId), inArray(photoAssets.id, part)))
      .all(),
  );
  const byId = new Map(toAssets(rows).map((asset) => [asset.id, asset]));
  return ids.flatMap((id) => byId.get(id) ?? []);
}

export const VISIBLE = "a.deleted_at IS NULL AND a.hidden_by_live = 0";
