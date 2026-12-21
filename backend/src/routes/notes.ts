import { Elysia, t } from "elysia";
import { notes, notesAuth } from "../context";
import { NOTES_CONTEXTS, NOTES_TYPES, SYNC_BATCH_MAX } from "../shared/notes";

const itemId = t.String({ format: "uuid" });
const idParams = t.Object({ id: itemId });
const deviceId = t.String({ minLength: 1, maxLength: 100 });
const nullableTime = t.Nullable(t.Integer({ minimum: 0 }));
const change = t.Object({
  id: itemId,
  type: t.Union(NOTES_TYPES.map((v) => t.Literal(v))),
  baseRevision: t.Integer({ minimum: 0 }),
  context: t.Nullable(t.Union(NOTES_CONTEXTS.map((v) => t.Literal(v)))),
  subcategory: t.Nullable(t.String({ maxLength: 40 })),
  private: t.Boolean(),
  archivedAt: nullableTime,
  deletedAt: nullableTime,
  createdAt: t.Integer({ minimum: 0 }),
  data: t.Record(t.String(), t.Unknown()),
});
const gsdChoice = t.Object({
  categoryId: t.Integer({ minimum: 1 }),
  target: t.Union([t.Literal("context"), t.Literal("project")]),
  context: t.Nullable(t.Union(NOTES_CONTEXTS.map((v) => t.Literal(v)))),
});

export const notesRoutes = new Elysia().group("/api/notes", (app) =>
  app
    .use(notesAuth)
    .post("/sync", ({ userId, body }) => notes.sync.sync(userId, body), {
      body: t.Object({
        deviceId,
        schemaVersion: t.Integer({ minimum: 1 }),
        since: t.Integer({ minimum: 0 }),
        changes: t.Array(change, { maxItems: SYNC_BATCH_MAX }),
      }),
    })
    .get("/items/:id", ({ userId, params: { id } }) => notes.sync.get(userId, id), { params: idParams })
    .get("/items/:id/versions", ({ userId, params: { id } }) => notes.sync.versions(userId, id), {
      params: idParams,
    })
    .post(
      "/items/:id/resolve",
      ({ userId, params: { id }, body }) => notes.sync.resolve(userId, id, body.revision, body.deviceId),
      { params: idParams, body: t.Object({ revision: t.Integer({ minimum: 1 }), deviceId }) },
    )
    .delete(
      "/items/:id/purge",
      async ({ userId, params: { id } }) => {
        await notes.sync.purge(userId, id);
        return { success: true as const };
      },
      { params: idParams },
    )
    .get("/search", ({ userId, query }) => notes.search.search(userId, query.q, query.limit ?? 50), {
      query: t.Object({
        q: t.String({ minLength: 1, maxLength: 200 }),
        limit: t.Optional(t.Numeric({ minimum: 1, maximum: 200 })),
      }),
    })
    .post("/files", ({ userId, body }) => notes.files.upload(userId, body), {
      body: t.Object({ file: t.File() }),
    })
    .get("/files/:hash", ({ userId, params: { hash } }) => notes.files.find(userId, hash), {
      params: t.Object({ hash: t.String({ pattern: "^[a-f0-9]{64}$" }) }),
    })
    .get(
      "/export/:kind",
      async ({ userId, params: { kind } }) =>
        new Response(await notes.exports.zip(userId, kind), {
          headers: {
            "content-type": "application/zip",
            "content-disposition": `attachment; filename="notities-${kind}.zip"`,
          },
        }),
      { params: t.Object({ kind: t.Union([t.Literal("full"), t.Literal("safe")]) }) },
    )
    .post("/import/gsd", ({ userId, body }) => notes.importGsd.run(userId, body.choices, body.dryRun), {
      body: t.Object({ choices: t.Array(gsdChoice, { maxItems: 200 }), dryRun: t.Boolean() }),
    })
    .post(
      "/import/obsidian",
      ({ userId, body }) => notes.importObsidian.run(userId, body.file, body.dryRun === "true"),
      { body: t.Object({ file: t.File(), dryRun: t.Union([t.Literal("true"), t.Literal("false")]) }) },
    ),
);
