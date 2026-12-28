import { and, asc, count, desc, eq, inArray, lt, or, sql } from "drizzle-orm";
import db from "../../db/client";
import { photoAssets, photoJobs } from "../../db/schema";
import type { PhotoJobType } from "../../shared/photos";
import type { PhotoStatus } from "../../types/photos";
import { nowIso } from "./photos-records";

const MAX_ATTEMPTS = 3;
const LEASE_MS = 15 * 60 * 1000;
const VIDEO_LEASE_MS = 6 * 60 * 60 * 1000;

export type PhotoJobRow = typeof photoJobs.$inferSelect;

const ownedBy = (userId: number) =>
  inArray(photoJobs.assetId, db.select({ id: photoAssets.id }).from(photoAssets).where(eq(photoAssets.userId, userId)));

export class PhotosJobs {
  private seenAt: string | null = null;

  seen(): void {
    this.seenAt = nowIso();
  }

  get workerSeenAt(): string | null {
    return this.seenAt;
  }

  enqueue(assetId: string, type: PhotoJobType, priority = 0): void {
    const reset = { status: "queued" as const, priority, attempts: 0, error: null, lockedUntil: null };
    db.insert(photoJobs)
      .values({ id: crypto.randomUUID(), assetId, type, priority, createdAt: nowIso() })
      .onConflictDoUpdate({ target: [photoJobs.assetId, photoJobs.type], set: reset })
      .run();
  }

  find(jobId: string): PhotoJobRow | undefined {
    return db.select().from(photoJobs).where(eq(photoJobs.id, jobId)).get();
  }

  claim(types: PhotoJobType[], limit: number, now = new Date()) {
    return db.transaction(
      () => {
        const expired = and(eq(photoJobs.status, "running"), lt(photoJobs.lockedUntil, now.toISOString()));
        const exhausted = db
          .select()
          .from(photoJobs)
          .where(and(expired, sql`${photoJobs.attempts} >= ${MAX_ATTEMPTS}`))
          .all();
        for (const job of exhausted) this.giveUp(job, "lease expired");

        const rows = db
          .select({ job: photoJobs, asset: photoAssets })
          .from(photoJobs)
          .innerJoin(photoAssets, eq(photoAssets.id, photoJobs.assetId))
          .where(and(inArray(photoJobs.type, types), or(eq(photoJobs.status, "queued"), expired)))
          .orderBy(
            desc(photoJobs.priority),
            asc(sql`case ${photoJobs.type} when 'derive' then 0 when 'faces' then 1 else 2 end`),
            desc(photoAssets.takenAt),
          )
          .limit(limit)
          .all();

        for (const { job, asset } of rows) {
          const lease = asset.kind === "video" ? VIDEO_LEASE_MS : LEASE_MS;
          db.update(photoJobs)
            .set({
              status: "running",
              attempts: job.attempts + 1,
              lockedUntil: new Date(now.getTime() + lease).toISOString(),
            })
            .where(eq(photoJobs.id, job.id))
            .run();
        }
        return rows;
      },
      { behavior: "immediate" },
    );
  }

  complete(jobId: string): void {
    db.update(photoJobs).set({ status: "done", error: null, lockedUntil: null }).where(eq(photoJobs.id, jobId)).run();
  }

  fail(job: PhotoJobRow, error: string, permanent: boolean): void {
    if (permanent || job.attempts >= MAX_ATTEMPTS) this.giveUp(job, error);
    else {
      db.update(photoJobs).set({ status: "queued", error, lockedUntil: null }).where(eq(photoJobs.id, job.id)).run();
    }
  }

  drop(assetId: string, types: PhotoJobType[]): void {
    db.delete(photoJobs)
      .where(and(eq(photoJobs.assetId, assetId), inArray(photoJobs.type, types)))
      .run();
  }

  retryFailed(userId: number): { count: number } {
    const failed = and(eq(photoJobs.status, "failed"), ownedBy(userId));
    db.update(photoAssets)
      .set({ status: "pending" })
      .where(and(eq(photoAssets.userId, userId), eq(photoAssets.status, "failed")))
      .run();
    const rows = db
      .update(photoJobs)
      .set({ status: "queued", attempts: 0, error: null, lockedUntil: null })
      .where(failed)
      .returning({ id: photoJobs.id })
      .all();
    return { count: rows.length };
  }

  counts(userId: number): PhotoStatus["jobs"] {
    return db
      .select({ type: photoJobs.type, status: photoJobs.status, count: count() })
      .from(photoJobs)
      .where(ownedBy(userId))
      .groupBy(photoJobs.type, photoJobs.status)
      .all();
  }

  private giveUp(job: PhotoJobRow, error: string): void {
    db.update(photoJobs).set({ status: "failed", error, lockedUntil: null }).where(eq(photoJobs.id, job.id)).run();
    if (job.type === "derive") {
      db.update(photoAssets).set({ status: "failed" }).where(eq(photoAssets.id, job.assetId)).run();
    }
  }
}
