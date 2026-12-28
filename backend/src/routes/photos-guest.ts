import { Elysia, t } from "elysia";
import { photos } from "../context";
import { PhotosGuest } from "../modules/photos/photos-shares-guest";
import { getClientIp, RateLimiter } from "../security";
import {
  PHOTO_CHUNK_BYTES,
  PHOTO_ID_PATTERN,
  PHOTO_MAX_BYTES,
  PHOTO_PAGE_MAX,
  PHOTO_SHA_PATTERN,
  PHOTO_VARIANTS,
} from "../shared/photos";
import { NotFoundError, TooManyRequestsError, ValidationError } from "../utils/errors";

const WRONG_TOKEN_LIMIT = 30;
const WRONG_TOKEN_WINDOW_MS = 15 * 60 * 1000;

export const guestLimiter = new RateLimiter(WRONG_TOKEN_LIMIT, WRONG_TOKEN_WINDOW_MS);

const guest = new PhotosGuest(photos.shares, photos.assets, photos.uploads);

function limited<T>(request: Request, token: string, action: () => T): T {
  const key = `ip:${getClientIp(request)}`;
  const state = guestLimiter.check(key);
  if (!state.allowed) throw new TooManyRequestsError("auth.tooManyAttempts", state.retryAfter);
  try {
    photos.shares.resolve(token);
  } catch (error) {
    if (error instanceof NotFoundError) guestLimiter.hit(key);
    throw error;
  }
  return action();
}

const literals = <T extends string>(values: readonly T[]) => t.Union(values.map((value) => t.Literal(value)));
const strict = { additionalProperties: false } as const;
const token = t.String({ maxLength: 100 });
const uuid = t.String({ pattern: PHOTO_ID_PATTERN });
const tokenParams = t.Object({ token });
const uploadParams = t.Object({ token, id: uuid });

export const photosGuestRoutes = new Elysia().group("/api/photos-guest/:token", (app) =>
  app
    .get("/", ({ params, request }) => limited(request, params.token, () => guest.event(params.token)), {
      params: tokenParams,
    })
    .get(
      "/assets",
      ({ params, query, request }) =>
        limited(request, params.token, () => guest.page(params.token, query.cursor, query.limit)),
      {
        params: tokenParams,
        query: t.Object({
          cursor: t.Optional(t.String({ maxLength: 200 })),
          limit: t.Optional(t.Integer({ minimum: 1, maximum: PHOTO_PAGE_MAX })),
        }),
      },
    )
    .get(
      "/assets/:id/file/:variant",
      async ({ params, query, request }) =>
        limited(request, params.token, () =>
          guest.file(params.token, params.id, params.variant, request, query.download === "1"),
        ),
      {
        params: t.Object({ token, id: uuid, variant: literals(PHOTO_VARIANTS) }),
        query: t.Object({ download: t.Optional(t.String({ maxLength: 5 })) }),
      },
    )
    .post(
      "/uploads",
      ({ params, body, request }) => limited(request, params.token, () => guest.startUpload(params.token, body)),
      {
        params: tokenParams,
        body: t.Object(
          {
            guestName: t.String({ maxLength: 200 }),
            name: t.String({ minLength: 1, maxLength: 255 }),
            size: t.Integer({ minimum: 1, maximum: PHOTO_MAX_BYTES }),
            sha256: t.Optional(t.String({ pattern: PHOTO_SHA_PATTERN })),
          },
          strict,
        ),
      },
    )
    .put(
      "/uploads/:id",
      async ({ params, query, body, request }) => {
        if (!(body instanceof ArrayBuffer) || body.byteLength > PHOTO_CHUNK_BYTES) {
          throw new ValidationError("photos.chunkTooLarge");
        }
        return limited(request, params.token, () => guest.append(params.token, params.id, query.offset, body));
      },
      { parse: "arrayBuffer", params: uploadParams, query: t.Object({ offset: t.Integer({ minimum: 0 }) }) },
    )
    .post(
      "/uploads/:id/finish",
      async ({ params, request, server }) => {
        server?.timeout(request, 0);
        return limited(request, params.token, () => guest.finish(params.token, params.id));
      },
      { params: uploadParams },
    ),
);
