import { Elysia, t } from "elysia";
import { lists, listsAuth } from "../context";
import {
  COLLECTION_STYLES,
  GROUP_SCHEDULES,
  ITEM_STATUSES,
  LIST_ID_PATTERN,
  LIST_KINDS,
  OPTION_VERDICTS,
} from "../shared/lists";
import { TODO_COLORS, TODO_ICONS } from "../shared/todo";

const literals = <T extends string>(values: readonly T[]) => t.Union(values.map((value) => t.Literal(value)));
const strict = { additionalProperties: false } as const;
const text = t.String({ maxLength: 100_000 });
const line = t.String({ maxLength: 10_000 });
const uuid = t.String({ pattern: LIST_ID_PATTERN });
const idParams = t.Object({ id: uuid });
const entityParams = t.Object({ entity: literals(["lists", "groups", "items", "options", "runs"]), id: uuid });
const price = t.Nullable(t.Integer());
const position = t.Number();

const listBody = t.Object(
  {
    kind: t.Optional(literals(LIST_KINDS)),
    style: t.Optional(t.Nullable(literals(COLLECTION_STYLES))),
    name: t.Optional(line),
    color: t.Optional(literals(TODO_COLORS)),
    icon: t.Optional(literals(TODO_ICONS)),
    position: t.Optional(position),
  },
  strict,
);

const groupBody = t.Object(
  {
    listId: t.Optional(uuid),
    name: t.Optional(line),
    schedule: t.Optional(literals(GROUP_SCHEDULES)),
    position: t.Optional(position),
  },
  strict,
);

const itemBody = t.Object(
  {
    listId: t.Optional(uuid),
    groupId: t.Optional(t.Nullable(uuid)),
    title: t.Optional(text),
    note: t.Optional(text),
    author: t.Optional(t.Nullable(line)),
    url: t.Optional(t.Nullable(line)),
    priceCents: t.Optional(price),
    priceMaxCents: t.Optional(price),
    page: t.Optional(t.Nullable(t.Integer())),
    status: t.Optional(literals(ITEM_STATUSES)),
    position: t.Optional(position),
  },
  strict,
);

const optionBody = t.Object(
  {
    itemId: t.Optional(uuid),
    title: t.Optional(text),
    note: t.Optional(text),
    url: t.Optional(t.Nullable(line)),
    priceCents: t.Optional(price),
    verdict: t.Optional(literals(OPTION_VERDICTS)),
    position: t.Optional(position),
  },
  strict,
);

const runBody = t.Object(
  {
    listId: t.Optional(uuid),
    title: t.Optional(t.Nullable(text)),
    note: t.Optional(text),
    finished: t.Optional(t.Boolean()),
  },
  strict,
);

const checkBody = t.Object({ itemId: uuid, day: t.String({ maxLength: 10 }), checked: t.Boolean() }, strict);
const fileBody = t.Object({ file: t.File() });

export const listsRoutes = new Elysia().group("/api/lists", (app) =>
  app
    .use(listsAuth)
    .get("/", ({ userId }) => lists.overview.snapshot(userId))
    .put("/lists/:id", ({ userId, params: { id }, body }) => lists.catalog.upsertList(userId, id, body), {
      params: idParams,
      body: listBody,
    })
    .put("/groups/:id", ({ userId, params: { id }, body }) => lists.catalog.upsertGroup(userId, id, body), {
      params: idParams,
      body: groupBody,
    })
    .put("/items/:id", ({ userId, params: { id }, body }) => lists.items.upsertItem(userId, id, body), {
      params: idParams,
      body: itemBody,
    })
    .put("/options/:id", ({ userId, params: { id }, body }) => lists.items.upsertOption(userId, id, body), {
      params: idParams,
      body: optionBody,
    })
    .put("/runs/:id", ({ userId, params: { id }, body }) => lists.runs.upsert(userId, id, body), {
      params: idParams,
      body: runBody,
    })
    .put("/runs/:id/checks", ({ userId, params: { id }, body }) => lists.runs.setCheck(userId, id, body), {
      params: idParams,
      body: checkBody,
    })
    .delete("/:entity/:id", ({ userId, params }) => lists.lifecycle.remove(userId, params.entity, params.id), {
      params: entityParams,
    })
    .post("/:entity/:id/restore", ({ userId, params }) => lists.lifecycle.restore(userId, params.entity, params.id), {
      params: entityParams,
    })
    .post("/items/:id/preview", ({ userId, params: { id } }) => lists.previews.previewItem(userId, id), {
      params: idParams,
    })
    .post("/options/:id/preview", ({ userId, params: { id } }) => lists.previews.previewOption(userId, id), {
      params: idParams,
    })
    .post("/items/:id/image", ({ userId, params: { id }, body }) => lists.images.setItemImage(userId, id, body), {
      params: idParams,
      body: fileBody,
    })
    .delete("/items/:id/image", ({ userId, params: { id } }) => lists.images.clearItemImage(userId, id), {
      params: idParams,
    })
    .post("/options/:id/image", ({ userId, params: { id }, body }) => lists.images.setOptionImage(userId, id, body), {
      params: idParams,
      body: fileBody,
    })
    .delete("/options/:id/image", ({ userId, params: { id } }) => lists.images.clearOptionImage(userId, id), {
      params: idParams,
    }),
);
