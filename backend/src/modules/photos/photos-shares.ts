import { and, eq, inArray } from "drizzle-orm";
import db from "../../db/client";
import { users } from "../../db/schema";
import { photoEvents, photoShares } from "../../db/schema/photos";
import { moduleNamesByUser } from "../../auth/modules";
import { PHOTO_SHARE_DEFAULT_DAYS } from "../../shared/photos";
import type { PhotoShare } from "../../types/photos";
import { NotFoundError, orNotFound } from "../../utils/errors";
import { nowIso } from "./photos-records";

export const SHARE_TOKEN_LENGTH = 24;
const ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
const DAY_MS = 86_400_000;

export type ShareRow = typeof photoShares.$inferSelect;

export interface ShareSettings {
  allowUpload: boolean;
  allowDownload: boolean;
  expires: boolean;
}

export function shareToken(): string {
  let token = "";
  while (token.length < SHARE_TOKEN_LENGTH) {
    for (const byte of crypto.getRandomValues(new Uint8Array(SHARE_TOKEN_LENGTH))) {
      if (byte < 248 && token.length < SHARE_TOKEN_LENGTH) token += ALPHABET[byte % ALPHABET.length];
    }
  }
  return token;
}

const expiry = () => new Date(Date.now() + PHOTO_SHARE_DEFAULT_DAYS * DAY_MS).toISOString();
const isLive = (row: ShareRow) => !row.revokedAt && (!row.expiresAt || row.expiresAt > nowIso());

const toShare = (row: ShareRow): PhotoShare => ({
  id: row.id,
  eventId: row.eventId,
  token: row.token,
  allowUpload: row.allowUpload,
  allowDownload: row.allowDownload,
  expiresAt: row.expiresAt,
  createdAt: row.createdAt,
});

export class PhotosShares {
  get(userId: number, eventId: string): PhotoShare | null {
    this.ownedEvent(userId, eventId);
    const row = this.current(eventId);
    return row && isLive(row) ? toShare(row) : null;
  }

  save(userId: number, eventId: string, settings: ShareSettings): PhotoShare {
    this.ownedEvent(userId, eventId);
    const { allowUpload, allowDownload } = settings;
    const current = this.current(eventId);
    db.update(photoEvents).set({ status: "confirmed" }).where(eq(photoEvents.id, eventId)).run();
    if (current && isLive(current)) {
      const expiresAt = settings.expires ? (current.expiresAt ?? expiry()) : null;
      const changes = { allowUpload, allowDownload, expiresAt };
      db.update(photoShares).set(changes).where(eq(photoShares.id, current.id)).run();
      return toShare({ ...current, ...changes });
    }
    const row: ShareRow = {
      id: current?.id ?? crypto.randomUUID(),
      userId,
      eventId,
      token: shareToken(),
      allowUpload,
      allowDownload,
      expiresAt: settings.expires ? expiry() : null,
      revokedAt: null,
      createdAt: nowIso(),
    };
    db.insert(photoShares).values(row).onConflictDoUpdate({ target: photoShares.id, set: row }).run();
    return toShare(row);
  }

  renew(userId: number, eventId: string): PhotoShare {
    this.ownedEvent(userId, eventId);
    const current = this.current(eventId);
    const row = orNotFound(current && !current.revokedAt ? current : null, "photos.shareNotFound");
    const changes = { token: shareToken(), expiresAt: row.expiresAt ? expiry() : null };
    db.update(photoShares).set(changes).where(eq(photoShares.id, row.id)).run();
    return toShare({ ...row, ...changes });
  }

  revoke(userId: number, eventId: string): { success: true } {
    this.ownedEvent(userId, eventId);
    db.update(photoShares).set({ revokedAt: nowIso() }).where(eq(photoShares.eventId, eventId)).run();
    return { success: true };
  }

  resolve(token: string): ShareRow {
    const row = db.select().from(photoShares).where(eq(photoShares.token, token)).get();
    if (!row || !isLive(row) || !this.ownerActive(row.userId)) throw new NotFoundError("photos.shareNotFound");
    const event = db
      .select({ id: photoEvents.id })
      .from(photoEvents)
      .where(and(eq(photoEvents.id, row.eventId), inArray(photoEvents.status, ["confirmed", "suggested"])))
      .get();
    return orNotFound(event ? row : null, "photos.shareNotFound");
  }

  private ownerActive(userId: number): boolean {
    const owner = db.select({ isPaused: users.isPaused }).from(users).where(eq(users.userId, userId)).get();
    return !!owner && owner.isPaused !== 1 && (moduleNamesByUser([userId]).get(userId) ?? []).includes("photos");
  }

  private current(eventId: string): ShareRow | undefined {
    return db.select().from(photoShares).where(eq(photoShares.eventId, eventId)).get();
  }

  private ownedEvent(userId: number, eventId: string): void {
    const event = db
      .select({ id: photoEvents.id, status: photoEvents.status })
      .from(photoEvents)
      .where(and(eq(photoEvents.id, eventId), eq(photoEvents.userId, userId)))
      .get();
    orNotFound(event && event.status !== "dismissed" ? event : null, "photos.eventNotFound");
  }
}
