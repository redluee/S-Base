import { Elysia } from "elysia";
import { auth, dashboard, sessionAuth } from "../context";

export const dashboardRoutes = new Elysia().group("/api/dashboard", (app) =>
  app
    .use(sessionAuth)
    .onAfterHandle(({ set }) => {
      set.headers["Cache-Control"] = "no-store";
    })
    .get("/", ({ userId }) => dashboard.glances(userId, auth.getUserModules(userId))),
);
