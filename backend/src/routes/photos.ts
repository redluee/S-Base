import { Elysia, t } from "elysia";
import { photos, photosAuth, photosUploadAuth } from "../context";
import { getClientIp } from "../security";
import {
  PHOTO_BULK_MAX,
  PHOTO_CHUNK_BYTES,
  PHOTO_ID_PATTERN,
  PHOTO_MAX_BYTES,
  PHOTO_PAGE_MAX,
  PHOTO_SHA_PATTERN,
  PHOTO_VARIANTS,
} from "../shared/photos";
import { UnauthorizedError, ValidationError } from "../utils/errors";

const literals = <T extends string>(values: readonly T[]) => t.Union(values.map((value) => t.Literal(value)));
const strict = { additionalProperties: false } as const;
const uuid = t.String({ pattern: PHOTO_ID_PATTERN });
const sha256 = t.String({ pattern: PHOTO_SHA_PATTERN });
const idParams = t.Object({ id: uuid });
const wallClock = t.String({ pattern: "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}$" });
const day = t.String({ pattern: "^\\d{4}-\\d{2}-\\d{2}(T\\d{2}:\\d{2}:\\d{2})?$" });
const limit = t.Integer({ minimum: 1, maximum: PHOTO_PAGE_MAX });
const cursor = t.String({ maxLength: 200 });

const listQuery = t.Object({
  cursor: t.Optional(cursor),
  limit: t.Optional(limit),
  eventId: t.Optional(uuid),
  placeId: t.Optional(uuid),
  personId: t.Optional(uuid),
  favorite: t.Optional(t.Boolean()),
  month: t.Optional(t.String({ pattern: "^\\d{4}-\\d{2}$" })),
  everydayStart: t.Optional(day),
  everydayEnd: t.Optional(day),
  noPlace: t.Optional(t.Boolean()),
});

const bulkBody = t.Object(
  {
    ids: t.Array(uuid, { minItems: 1, maxItems: PHOTO_BULK_MAX }),
    action: literals(["favorite", "unfavorite", "trash", "restore", "purge", "moveToEvent", "setPlace"]),
    eventId: t.Optional(t.Nullable(uuid)),
    placeId: t.Optional(t.Nullable(uuid)),
  },
  strict,
);

const startBody = t.Object(
  {
    name: t.String({ minLength: 1, maxLength: 255 }),
    size: t.Integer({ minimum: 1, maximum: PHOTO_MAX_BYTES }),
    sha256: t.Optional(sha256),
    modifiedAt: t.Optional(t.String({ maxLength: 40 })),
    folder: t.Optional(t.String({ maxLength: 500 })),
    eventId: t.Optional(uuid),
    manual: t.Optional(t.Boolean()),
  },
  strict,
);

const library = new Elysia({ prefix: "/api/photos" })
  .use(photosAuth)
  .get("/assets", ({ userId, query }) => photos.browse.list(userId, query), { query: listQuery })
  .get("/assets/:id", ({ userId, params: { id } }) => photos.assets.detail(userId, id), { params: idParams })
  .patch("/assets/:id", ({ userId, params: { id }, body }) => photos.assets.update(userId, id, body), {
    params: idParams,
    body: t.Object({ takenAt: t.Optional(wallClock), favorite: t.Optional(t.Boolean()) }, strict),
  })
  .post(
    "/assets/bulk",
    async ({ userId, body }) => {
      const { action } = body;
      return action === "trash" || action === "restore" || action === "purge"
        ? photos.trash.bulk(userId, body.ids, action)
        : photos.assets.bulk(userId, { ...body, action });
    },
    { body: bulkBody },
  )
  .get(
    "/assets/:id/file/:variant",
    async ({ userId, params: { id, variant }, query, request }) =>
      photos.assets.fileResponse(photos.assets.owned(userId, id), variant, request, query.download === "1"),
    {
      params: t.Object({ id: uuid, variant: literals(PHOTO_VARIANTS) }),
      query: t.Object({ download: t.Optional(t.String({ maxLength: 5 })) }),
    },
  )
  .get("/months", ({ userId }) => photos.browse.months(userId))
  .get("/years", ({ userId }) => photos.browse.years(userId))
  .get("/trash", ({ userId, query }) => photos.browse.trash(userId, query), {
    query: t.Object({ cursor: t.Optional(cursor), limit: t.Optional(limit) }),
  })
  .delete("/trash", async ({ userId }) => photos.trash.empty(userId))
  .get("/status", ({ userId }) => photos.worker.status(userId))
  .post("/jobs/retry", ({ userId }) => photos.jobs.retryFailed(userId))
  .post("/devices/pairing", ({ userId }) => photos.devices.createPairing(userId))
  .get("/devices", ({ userId }) => photos.devices.list(userId))
  .delete("/devices/:id", ({ userId, params: { id } }) => photos.devices.remove(userId, id), { params: idParams });

const uploads = new Elysia({ prefix: "/api/photos" })
  .use(photosUploadAuth)
  .post("/uploads/check", ({ userId, body }) => ({ known: photos.uploads.check(userId, body.hashes) }), {
    body: t.Object({ hashes: t.Array(sha256, { maxItems: 1000 }) }, strict),
  })
  .post(
    "/uploads",
    ({ userId, source, body: { eventId, manual, ...input } }) =>
      photos.uploads.start({ userId, source, eventId, manual }, input),
    { body: startBody },
  )
  .put(
    "/uploads/:id",
    async ({ userId, source, params: { id }, query, body }) => {
      if (!(body instanceof ArrayBuffer) || body.byteLength > PHOTO_CHUNK_BYTES) {
        throw new ValidationError("photos.chunkTooLarge");
      }
      return photos.uploads.append({ userId, source }, id, query.offset, body);
    },
    { parse: "arrayBuffer", params: idParams, query: t.Object({ offset: t.Integer({ minimum: 0 }) }) },
  )
  .get("/uploads/:id", ({ userId, source, params: { id } }) => photos.uploads.offset({ userId, source }, id), {
    params: idParams,
  })
  .post(
    "/uploads/:id/finish",
    async ({ userId, source, params: { id }, request, server }) => {
      server?.timeout(request, 0);
      return photos.uploads.finish({ userId, source }, id);
    },
    { params: idParams },
  )
  .delete("/uploads/:id", async ({ userId, source, params: { id } }) => photos.uploads.cancel({ userId, source }, id), {
    params: idParams,
  })
  .get("/devices/me", ({ username, deviceId }) => {
    if (!deviceId) throw new UnauthorizedError();
    return { deviceId, username, freeBytes: photos.storage.freeBytes() };
  });

const pairing = new Elysia({ prefix: "/api/photos" }).post(
  "/devices/claim",
  ({ body: { code, name }, request }) => photos.devices.claim(code, name, getClientIp(request)),
  {
    body: t.Object(
      { code: t.String({ minLength: 1, maxLength: 20 }), name: t.String({ minLength: 1, maxLength: 100 }) },
      strict,
    ),
  },
);

export const photosRoutes = new Elysia().use(library).use(uploads).use(pairing);
