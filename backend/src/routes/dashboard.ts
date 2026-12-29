import { Elysia, t } from "elysia";
import { auth, dashboard, sessionAuth } from "../context";
import { DASHBOARD_MODULES, DASHBOARD_MONEY_MODULES, DASHBOARD_TILE_SIZES } from "../shared/dashboard";
import { literals } from "../utils/schema";

const moduleList = t.Array(literals(DASHBOARD_MODULES), { uniqueItems: true });
const layoutBody = t.Object({
  order: moduleList,
  sizes: t.Partial(t.Record(literals(DASHBOARD_MODULES), literals(DASHBOARD_TILE_SIZES)), {
    additionalProperties: false,
  }),
  collapsed: moduleList,
  chartOnly: t.Array(literals(DASHBOARD_MONEY_MODULES), { uniqueItems: true }),
});

export const dashboardRoutes = new Elysia().group("/api/dashboard", (app) =>
  app
    .use(sessionAuth)
    .onAfterHandle(({ set }) => {
      set.headers["Cache-Control"] = "no-store";
    })
    .get("/", ({ userId }) => dashboard.glances(userId, auth.getUserModules(userId)))
    .get("/layout", ({ userId }) => dashboard.layouts.get(userId))
    .put("/layout", ({ userId, body }) => dashboard.layouts.save(userId, body), { body: layoutBody }),
);
