import { Elysia, t } from "elysia";
import { photos, photosAuth } from "../context";
import { isCalendarDate } from "../shared/dates";
import { PHOTO_BULK_MAX, PHOTO_ID_PATTERN, PHOTO_PAGE_MAX } from "../shared/photos";
import { ValidationError } from "../utils/errors";
import { fileResponse } from "../utils/file-response";

const strict = { additionalProperties: false } as const;
const uuid = t.String({ pattern: PHOTO_ID_PATTERN });
const idParams = t.Object({ id: uuid });
const title = t.String({ maxLength: 200 });
const name = t.String({ maxLength: 120 });
const lat = t.Nullable(t.Number({ minimum: -90, maximum: 90 }));
const lon = t.Nullable(t.Number({ minimum: -180, maximum: 180 }));
const otherBody = t.Object({ otherId: uuid }, strict);
const shareBody = t.Object({ allowUpload: t.Boolean(), allowDownload: t.Boolean(), expires: t.Boolean() }, strict);

const events = new Elysia({ prefix: "/api/photos" })
  .use(photosAuth)
  .get("/timeline", ({ userId, query }) => photos.timeline.page(userId, query.cursor), {
    query: t.Object({ cursor: t.Optional(t.String({ maxLength: 200 })) }),
  })
  .get(
    "/flashbacks",
    ({ userId, query }) => {
      if (query.date !== undefined && !isCalendarDate(query.date)) throw new ValidationError("common.invalidRequest");
      return photos.flashbacks.list(userId, query.date);
    },
    { query: t.Object({ date: t.Optional(t.String({ maxLength: 10 })) }) },
  )
  .get("/events/:id", ({ userId, params: { id } }) => photos.events.get(userId, id), { params: idParams })
  .post("/events", ({ userId, body }) => photos.events.create(userId, body), {
    body: t.Object({ title, assetIds: t.Array(uuid, { minItems: 1, maxItems: PHOTO_BULK_MAX }) }, strict),
  })
  .patch("/events/:id", ({ userId, params: { id }, body }) => photos.events.update(userId, id, body), {
    params: idParams,
    body: t.Object(
      {
        title: t.Optional(title),
        coverId: t.Optional(uuid),
        status: t.Optional(t.Union([t.Literal("confirmed"), t.Literal("dismissed")])),
      },
      strict,
    ),
  })
  .delete("/events/:id", ({ userId, params: { id } }) => photos.events.remove(userId, id), { params: idParams })
  .post("/events/:id/merge", ({ userId, params: { id }, body }) => photos.events.merge(userId, id, body.otherId), {
    params: idParams,
    body: otherBody,
  })
  .post("/events/:id/split", ({ userId, params: { id }, body }) => photos.events.split(userId, id, body.at), {
    params: idParams,
    body: t.Object({ at: t.String({ pattern: "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}$" }) }, strict),
  })
  .get("/events/:id/share", ({ userId, params: { id } }) => Response.json(photos.shares.get(userId, id)), {
    params: idParams,
  })
  .put("/events/:id/share", ({ userId, params: { id }, body }) => photos.shares.save(userId, id, body), {
    params: idParams,
    body: shareBody,
  })
  .delete("/events/:id/share", ({ userId, params: { id } }) => photos.shares.revoke(userId, id), { params: idParams })
  .post("/events/:id/share/renew", ({ userId, params: { id } }) => photos.shares.renew(userId, id), {
    params: idParams,
  });

const places = new Elysia({ prefix: "/api/photos" })
  .use(photosAuth)
  .get("/places", ({ userId }) => photos.places.list(userId))
  .get("/places/search", ({ userId, query }) => photos.places.search(userId, query.q), {
    query: t.Object({ q: t.String({ maxLength: 100 }) }),
  })
  .post("/places", ({ userId, body }) => photos.places.create(userId, body), {
    body: t.Object(
      { name, country: t.Optional(t.Nullable(name)), lat: t.Optional(lat), lon: t.Optional(lon), custom: t.Boolean() },
      strict,
    ),
  })
  .patch("/places/:id", ({ userId, params: { id }, body }) => photos.places.update(userId, id, body), {
    params: idParams,
    body: t.Object({ name: t.Optional(name), lat: t.Optional(lat), lon: t.Optional(lon) }, strict),
  })
  .delete("/places/:id", ({ userId, params: { id } }) => photos.places.remove(userId, id), { params: idParams })
  .get("/search", async ({ userId, query }) => photos.search.search(userId, query.q, query.limit), {
    query: t.Object({
      q: t.String({ maxLength: 200 }),
      limit: t.Optional(t.Integer({ minimum: 1, maximum: PHOTO_PAGE_MAX })),
    }),
  });

const people = new Elysia({ prefix: "/api/photos" })
  .use(photosAuth)
  .get("/people", ({ userId, query }) => photos.people.list(userId, query.hidden), {
    query: t.Object({ hidden: t.Optional(t.Boolean()) }),
  })
  .get("/people/review", ({ userId, query }) => Response.json(photos.people.review(userId, query.skip?.split(","))), {
    query: t.Object({ skip: t.Optional(t.String({ maxLength: 20_000 })) }),
  })
  .patch("/people/:id", ({ userId, params: { id }, body }) => photos.people.update(userId, id, body), {
    params: idParams,
    body: t.Object({ name: t.Optional(name), hidden: t.Optional(t.Boolean()), coverFaceId: t.Optional(uuid) }, strict),
  })
  .post("/people/:id/merge", ({ userId, params: { id }, body }) => photos.people.merge(userId, id, body.otherId), {
    params: idParams,
    body: otherBody,
  })
  .post(
    "/faces/:id/answer",
    ({ userId, params: { id }, body }) => photos.people.answer(userId, id, body.personId, body.same),
    { params: idParams, body: t.Object({ personId: uuid, same: t.Boolean() }, strict) },
  )
  .put("/faces/:id/person", ({ userId, params: { id }, body }) => photos.people.assign(userId, id, body), {
    params: idParams,
    body: t.Object({ personId: t.Optional(t.Nullable(uuid)), name: t.Optional(name) }, strict),
  })
  .get(
    "/faces/:id/image",
    ({ userId, params: { id }, request }) =>
      fileResponse(photos.faces.image(userId, id), request, {
        name: "face.webp",
        download: false,
        cacheControl: "private, max-age=3600",
      }),
    { params: idParams },
  );

export const photosOrganizeRoutes = new Elysia().use(events).use(places).use(people);
