import { and, count, desc, eq, inArray } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoEvents } from "../../db/schema";
import type { DashboardPhotos } from "../../types/dashboard";
import { eventViews } from "../photos/photos-event-view";
import { visibleAssets } from "../photos/photos-records";

export class DashboardPhotoLibrary {
  glance(userId: number): DashboardPhotos {
    const own = eq(photoEvents.userId, userId);
    const assets = db.select({ n: count() }).from(photoAssets).where(visibleAssets(userId)).get()?.n ?? 0;
    const suggestions =
      db
        .select({ n: count() })
        .from(photoEvents)
        .where(and(own, eq(photoEvents.status, "suggested")))
        .get()?.n ?? 0;
    const row = db
      .select()
      .from(photoEvents)
      .where(and(own, inArray(photoEvents.status, ["suggested", "confirmed"])))
      .orderBy(desc(photoEvents.endAt))
      .limit(1)
      .get();
    const latest = row ? eventViews(userId, [row])[0] : null;
    return {
      assets,
      suggestions,
      latest: latest
        ? { id: latest.id, title: latest.title, count: latest.count, coverId: latest.cover?.id ?? null }
        : null,
    };
  }
}
