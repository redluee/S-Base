import { timingSafeEqual } from "node:crypto";
import { Elysia, t } from "elysia";
import { photos } from "../context";
import { PHOTO_COLOR_KEYS, PHOTO_ID_PATTERN, PHOTO_JOB_TYPES } from "../shared/photos";
import { AppError, UnauthorizedError } from "../utils/errors";

const literals = <T extends string>(values: readonly T[]) => t.Union(values.map((value) => t.Literal(value)));
const strict = { additionalProperties: false } as const;
const idParams = t.Object({ id: t.String({ pattern: PHOTO_ID_PATTERN }) });
const dimension = t.Integer({ minimum: 1 });
const embedding = t.String({ minLength: 1, maxLength: 20_000 });

const deriveBody = t.Object(
  {
    width: dimension,
    height: dimension,
    durationMs: t.Nullable(t.Integer({ minimum: 0 })),
    takenAt: t.Nullable(t.String({ pattern: "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}$" })),
    lat: t.Nullable(t.Number({ minimum: -90, maximum: 90 })),
    lon: t.Nullable(t.Number({ minimum: -180, maximum: 180 })),
    camera: t.Nullable(t.String({ maxLength: 200 })),
    contentId: t.Nullable(t.String({ maxLength: 200 })),
    tint: t.String({ maxLength: 32 }),
    colors: t.Array(literals(PHOTO_COLOR_KEYS), { maxItems: PHOTO_COLOR_KEYS.length }),
    hasLive: t.Boolean(),
  },
  strict,
);

const facesBody = t.Object(
  {
    faces: t.Array(
      t.Object(
        {
          x: t.Number(),
          y: t.Number(),
          w: t.Number(),
          h: t.Number(),
          score: t.Number(),
          quality: t.Number(),
          embedding,
        },
        strict,
      ),
      { maxItems: 500 },
    ),
  },
  strict,
);

const embedBody = t.Object(
  {
    embedding,
    labels: t.Array(t.Object({ nl: t.String({ maxLength: 100 }), en: t.String({ maxLength: 100 }) }, strict), {
      maxItems: 100,
    }),
  },
  strict,
);

const digest = (value: string) => new Bun.CryptoHasher("sha256").update(value).digest();

function requireWorker(request: Request): void {
  const expected = process.env.PHOTOS_WORKER_TOKEN;
  if (!expected) throw new AppError(503, "photos.workerUnavailable");
  const provided = /^Bearer (.+)$/.exec(request.headers.get("authorization") ?? "")?.[1];
  if (!provided || !timingSafeEqual(digest(provided), digest(expected))) throw new UnauthorizedError();
}

export const photosWorkerRoutes = new Elysia({ prefix: "/api/photos/worker" })
  .derive(({ request }) => {
    requireWorker(request);
    return {};
  })
  .post("/claim", ({ body: { types, limit } }) => photos.worker.claim(types, limit), {
    body: t.Object(
      { types: t.Array(literals(PHOTO_JOB_TYPES), { minItems: 1 }), limit: t.Integer({ minimum: 1, maximum: 100 }) },
      strict,
    ),
  })
  .post("/jobs/:id/derive", ({ params: { id }, body }) => photos.worker.derive(id, body), {
    params: idParams,
    body: deriveBody,
  })
  .post("/jobs/:id/faces", ({ params: { id }, body }) => photos.worker.faces(id, body), {
    params: idParams,
    body: facesBody,
  })
  .post("/jobs/:id/embed", ({ params: { id }, body }) => photos.worker.embed(id, body), {
    params: idParams,
    body: embedBody,
  })
  .post("/jobs/:id/fail", ({ params: { id }, body }) => photos.worker.fail(id, body.error, body.permanent ?? false), {
    params: idParams,
    body: t.Object({ error: t.String({ maxLength: 5000 }), permanent: t.Optional(t.Boolean()) }, strict),
  });
