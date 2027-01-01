import { and, eq, lt } from "drizzle-orm";
import { Elysia } from "elysia";
import { auth } from "../context";
import { readSessionId } from "../auth/session-cookie";
import db from "../db/client";
import { handledRequests } from "../db/schema";
import { AppError, ConflictError, UnauthorizedError } from "./errors";

export const IDEMPOTENCY_HEADER = "idempotency-key";
const KEY_PATTERN = /^[A-Za-z0-9-]{8,64}$/;
const KEPT_DAYS = 30;

const running = new Set<string>();
const claimed = new WeakMap<Request, { id: string; userId: number; key: string }>();

const describe = (request: Request) => `${request.method} ${new URL(request.url).pathname}`;

function userOf(request: Request): number | null {
  try {
    return auth.sessionUser(readSessionId(undefined, request)).userId;
  } catch (error) {
    if (error instanceof UnauthorizedError) return null;
    throw error;
  }
}

function forgetOld(now = Date.now()) {
  const before = new Date(now - KEPT_DAYS * 24 * 60 * 60 * 1000).toISOString();
  db.delete(handledRequests).where(lt(handledRequests.createdAt, before)).run();
}

function release(request: Request) {
  const claim = claimed.get(request);
  if (!claim) return;
  claimed.delete(request);
  running.delete(claim.id);
}

export const idempotency = new Elysia({ name: "idempotency" })
  .onBeforeHandle({ as: "global" }, ({ request }) => {
    const key = request.headers.get(IDEMPOTENCY_HEADER);
    if (!key || request.method === "GET" || !KEY_PATTERN.test(key)) return;
    const userId = userOf(request);
    if (userId === null) return;
    const handled = db
      .select()
      .from(handledRequests)
      .where(and(eq(handledRequests.userId, userId), eq(handledRequests.key, key)))
      .get();
    if (handled) {
      if (handled.request !== describe(request)) throw new ConflictError("common.keyReused");
      return new Response(handled.response, { headers: { "Content-Type": "application/json" } });
    }
    const id = `${userId}:${key}`;
    if (running.has(id)) throw new AppError(425, "common.stillBusy");
    running.add(id);
    claimed.set(request, { id, userId, key });
  })
  .onAfterHandle({ as: "global" }, ({ request, response }) => {
    const claim = claimed.get(request);
    if (!claim) return;
    if (!(response instanceof Response)) {
      forgetOld();
      db.insert(handledRequests)
        .values({
          userId: claim.userId,
          key: claim.key,
          request: describe(request),
          response: JSON.stringify(response ?? null),
          createdAt: new Date().toISOString(),
        })
        .onConflictDoNothing()
        .run();
    }
    release(request);
  })
  .onError({ as: "global" }, ({ request }) => release(request));
