import { Elysia, t } from "elysia";
import { IMAGE_EXTENSIONS, saveUpload } from "../utils/uploads";
import { literals } from "../utils/schema";
import { SESSION_STATUS_FILTERS } from "../shared/workout";
import { workout, workoutAuth } from "../context";
import {
  idParams,
  measurementSaveBody,
  measurementUpdateBody,
  sessionCompleteBody,
  sessionCreateBody,
  sessionUpdateBody,
  sportBody,
  templateCreateBody,
  templateUpdateBody,
} from "../modules/workout";

const searchQuery = t.Object({ q: t.Optional(t.String()) });
const sportDayParams = t.Object({ date: t.String(), id: t.Numeric() });

export const workoutRoutes = new Elysia()
  .group("/api/workouts", (app) =>
    app
      .use(workoutAuth)
      .get("/templates", ({ userId }) => workout.templates.list(userId))
      .patch("/templates/reorder", ({ body, userId }) => workout.templates.reorder(userId, body.templateIds), {
        body: t.Object({ templateIds: t.Array(t.Number()) }),
      })
      .get("/templates/:id", ({ params: { id }, userId }) => workout.templates.get(id, userId), { params: idParams })
      .post("/templates", ({ body, userId }) => workout.templates.create(userId, body), { body: templateCreateBody })
      .put("/templates/:id", ({ params: { id }, body, userId }) => workout.templates.update(id, userId, body), {
        params: idParams,
        body: templateUpdateBody,
      })
      .delete("/templates/:id", ({ params: { id }, userId }) => workout.templates.remove(id, userId), {
        params: idParams,
      })
      .get("/sessions", ({ query, userId }) => workout.sessions.list(userId, query.status, query.q), {
        query: t.Object({ status: t.Optional(literals(SESSION_STATUS_FILTERS)), q: t.Optional(t.String()) }),
      })
      .get("/sessions/:id", ({ params: { id }, userId }) => workout.sessions.get(id, userId), { params: idParams })
      .get(
        "/sessions/:id/prs",
        ({ params: { id }, query, userId }) => workout.stats.sessionPRs(id, userId, query.duration),
        { params: idParams, query: t.Object({ duration: t.Optional(t.Numeric({ minimum: 0 })) }) },
      )
      .post(
        "/sessions",
        ({ body, userId }) =>
          workout.sessions.create(userId, body?.templateId || undefined, body?.force === true, body?.startedAt),
        { body: sessionCreateBody },
      )
      .patch("/sessions/:id", ({ params: { id }, body, userId }) => workout.sessions.update(id, userId, body), {
        params: idParams,
        body: sessionUpdateBody,
      })
      .patch(
        "/sessions/:id/complete",
        ({ params: { id }, body, userId }) => workout.sessions.complete(id, userId, body?.completedAt),
        { params: idParams, body: sessionCompleteBody },
      )
      .delete("/sessions/:id", ({ params: { id }, userId }) => workout.sessions.remove(id, userId), {
        params: idParams,
      })
      .get("/activity", ({ userId }) => workout.activity.history(userId))
      .get("/sports", ({ userId }) => workout.sports.list(userId))
      .post("/sports", ({ body, userId }) => workout.sports.create(userId, body), { body: sportBody })
      .put("/sports/:id", ({ params: { id }, body, userId }) => workout.sports.update(userId, id, body), {
        params: idParams,
        body: sportBody,
      })
      .delete("/sports/:id", ({ params: { id }, userId }) => workout.sports.remove(userId, id), { params: idParams })
      .put("/sport-days/:date/:id", ({ params, userId }) => workout.sports.log(userId, params.date, params.id), {
        params: sportDayParams,
      })
      .delete("/sport-days/:date/:id", ({ params, userId }) => workout.sports.unlog(userId, params.date, params.id), {
        params: sportDayParams,
      })
      .get("/exercises", ({ userId }) => workout.exercises.list(userId))
      .get("/stats", ({ userId }) => workout.stats.summary(userId))
      .get("/records", ({ userId }) => workout.records.top(userId))
      .get("/exercises/suggest", ({ query: { q }, userId }) => (q ? workout.suggestions.exercises(userId, q) : []), {
        query: searchQuery,
      })
      .get("/suggest", ({ query: { q }, userId }) => (q ? workout.suggestions.search(userId, q) : []), {
        query: searchQuery,
      })
      .get(
        "/exercises/:name/progress",
        ({ params: { name }, query, userId }) => workout.exercises.progress(userId, name, query.equipment),
        { params: t.Object({ name: t.String() }), query: t.Object({ equipment: t.Optional(t.String()) }) },
      )
      .post(
        "/exercises/merge",
        ({ body, userId }) => workout.exercises.merge(userId, body.sourceName, body.targetName),
        { body: t.Object({ sourceName: t.String(), targetName: t.String() }) },
      ),
  )
  .group("/api/measurements", (app) =>
    app
      .use(workoutAuth)
      .get("/", ({ userId }) => workout.measurements.list(userId))
      .get("/latest", ({ userId }) => workout.measurements.getLatest(userId))
      .post("/", ({ body, userId }) => workout.measurements.save(userId, body), { body: measurementSaveBody })
      .put("/:id", ({ params: { id }, body, userId }) => workout.measurements.update(userId, id, body), {
        params: idParams,
        body: measurementUpdateBody,
      })
      .delete("/:id", ({ params: { id }, userId }) => workout.measurements.remove(id, userId), { params: idParams })
      .post(
        "/:id/photos",
        ({ params: { id }, body, userId }) => workout.measurements.addPhoto(id, userId, body.filePath),
        { params: idParams, body: t.Object({ filePath: t.String() }) },
      )
      .post(
        "/upload",
        async ({ body }) => {
          const { filePath } = await saveUpload(body, "workout", IMAGE_EXTENSIONS);
          return { filePath };
        },
        { body: t.Object({ file: t.File() }) },
      )
      .delete(
        "/photos/:photoId",
        ({ params: { photoId }, userId }) => workout.measurements.deletePhoto(photoId, userId),
        {
          params: t.Object({ photoId: t.Numeric() }),
        },
      ),
  );
