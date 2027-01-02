import { Elysia, t } from "elysia";
import { appearance, sessionAuth } from "../context";
import { ACCENT_PATTERN, ACCENT_TARGETS, THEME_CHOICES } from "../shared/appearance";
import { literals } from "../utils/schema";

const changeBody = t.Object({
  theme: t.Optional(literals(THEME_CHOICES)),
  accents: t.Optional(
    t.Partial(t.Record(literals(ACCENT_TARGETS), t.Union([t.String({ pattern: ACCENT_PATTERN }), t.Null()])), {
      additionalProperties: false,
    }),
  ),
});

export const appearanceRoutes = new Elysia().group("/api/appearance", (app) =>
  app
    .use(sessionAuth)
    .onAfterHandle(({ set }) => {
      set.headers["Cache-Control"] = "no-store";
    })
    .get("/", ({ userId }) => appearance.get(userId))
    .patch("/", ({ userId, body }) => appearance.update(userId, body), { body: changeBody }),
);
