import { randomBytes, randomInt } from "node:crypto";
import { and, desc, eq, lt } from "drizzle-orm";
import { AuthService } from "../../auth";
import db from "../../db/client";
import { photoDevices, photoPairings, users } from "../../db/schema";
import { RateLimiter } from "../../security";
import { PHOTO_PAIRING_MINUTES } from "../../shared/photos";
import type { PhotoDevice } from "../../types/photos";
import { NotFoundError, orNotFound, TooManyRequestsError, UnauthorizedError } from "../../utils/errors";
import { nowIso } from "./photos-records";

const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const CODE_LENGTH = 8;
const SEEN_THROTTLE_MS = 60_000;

const digest = (value: string) => new Bun.CryptoHasher("sha256").update(value).digest("hex");

const activeUser = (userId: number) => {
  const user = db
    .select({ username: users.username, isPaused: users.isPaused })
    .from(users)
    .where(eq(users.userId, userId))
    .get();
  return user && user.isPaused === 0 ? user : null;
};

export class PhotosDevices {
  constructor(
    private readonly limiter = new RateLimiter(10, 15 * 60 * 1000),
    private readonly access = new AuthService(),
  ) {}

  createPairing(userId: number): { code: string; expiresAt: string } {
    const code = Array.from({ length: CODE_LENGTH }, () => CODE_ALPHABET[randomInt(CODE_ALPHABET.length)]).join("");
    const expiresAt = new Date(Date.now() + PHOTO_PAIRING_MINUTES * 60_000).toISOString();
    db.delete(photoPairings).where(lt(photoPairings.expiresAt, nowIso())).run();
    db.insert(photoPairings)
      .values({ codeHash: digest(code), userId, expiresAt })
      .run();
    return { code, expiresAt };
  }

  claim(code: string, name: string, ip: string): { token: string; deviceId: string; username: string } {
    const limit = this.limiter.check(ip);
    if (!limit.allowed) throw new TooManyRequestsError("photos.tooManyAttempts", limit.retryAfter);
    const normalised = code.replace(/[\s-]/g, "").toUpperCase();
    const pairing = db
      .delete(photoPairings)
      .where(eq(photoPairings.codeHash, digest(normalised)))
      .returning()
      .get();
    const user = pairing && pairing.expiresAt > nowIso() ? activeUser(pairing.userId) : null;
    if (!pairing || !user || !this.access.moduleAccessCheck(pairing.userId, "photos")) {
      this.limiter.hit(ip);
      throw new NotFoundError("photos.pairingInvalid");
    }
    const token = randomBytes(32).toString("base64url");
    const deviceId = crypto.randomUUID();
    db.insert(photoDevices)
      .values({ id: deviceId, userId: pairing.userId, name, tokenHash: digest(token), createdAt: nowIso() })
      .run();
    return { token, deviceId, username: user.username };
  }

  list(userId: number): PhotoDevice[] {
    return db
      .select({
        id: photoDevices.id,
        name: photoDevices.name,
        createdAt: photoDevices.createdAt,
        lastSeenAt: photoDevices.lastSeenAt,
      })
      .from(photoDevices)
      .where(eq(photoDevices.userId, userId))
      .orderBy(desc(photoDevices.createdAt))
      .all();
  }

  remove(userId: number, id: string): { success: true } {
    const removed = db
      .delete(photoDevices)
      .where(and(eq(photoDevices.id, id), eq(photoDevices.userId, userId)))
      .returning({ id: photoDevices.id })
      .get();
    orNotFound(removed, "photos.deviceNotFound");
    return { success: true };
  }

  authenticate(token: string): { userId: number; username: string; deviceId: string } {
    const device = db
      .select()
      .from(photoDevices)
      .where(eq(photoDevices.tokenHash, digest(token)))
      .get();
    const user = device ? activeUser(device.userId) : null;
    if (!device || !user) throw new UnauthorizedError();
    if (!device.lastSeenAt || Date.now() - Date.parse(device.lastSeenAt) >= SEEN_THROTTLE_MS) {
      db.update(photoDevices).set({ lastSeenAt: nowIso() }).where(eq(photoDevices.id, device.id)).run();
    }
    return { userId: device.userId, username: user.username, deviceId: device.id };
  }
}
