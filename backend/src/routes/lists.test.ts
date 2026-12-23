import { beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import { hashPassword } from "../auth";
import db from "../db/client";
import { lists, modules, usermodulepermissions, users } from "../db/schema";
import type { ListItem, ListOption, ListRun, ListsSnapshot, SList } from "../types/lists";
import { call, login, upload } from "../test-http";
import { setupTestDb } from "../test-utils";

let admin: string;
let tester: string;
const id = () => crypto.randomUUID();

const put = (cookie: string, path: string, body: unknown) => call(cookie, "PUT", `/api/lists/${path}`, body);

async function json<T>(res: Response, status = 200): Promise<T> {
  expect(res.status).toBe(status);
  return (await res.json()) as T;
}

async function newList(cookie: string, kind = "wishlist"): Promise<SList> {
  return json(
    await put(cookie, `lists/${id()}`, {
      kind,
      name: "Voorbeeld",
      ...(kind === "collection" ? { style: "plain" } : {}),
    }),
  );
}

async function newItem(cookie: string, listId: string): Promise<ListItem> {
  return json(await put(cookie, `items/${id()}`, { listId, title: "Item", url: "https://shop.example.com/p" }));
}

async function errorKey(res: Response, status: number): Promise<string> {
  expect(res.status).toBe(status);
  return ((await res.json()) as { error: string }).error;
}

const pngForm = (name = "a.png") => [new File([new Uint8Array([137, 80, 78, 71])], name, { type: "image/png" })];

describe("lists routes", () => {
  beforeEach(async () => {
    await setupTestDb();
    db.delete(lists).run();
    admin = await login("admin");
    tester = await login("tester");
  });

  it("requires a login and the lists module", async () => {
    expect((await call("", "GET", "/api/lists")).status).toBe(401);
    expect((await put("", `lists/${id()}`, { kind: "wishlist", name: "x" })).status).toBe(401);
    const { userId } = db
      .insert(users)
      .values({ username: "lists-no-module", pswdHash: await hashPassword("lists-no-module") })
      .returning()
      .get();
    const other = db.select().from(modules).where(eq(modules.moduleName, "workout")).get();
    if (other) db.insert(usermodulepermissions).values({ userId, moduleId: other.moduleId }).run();
    const denied = await login("lists-no-module");
    expect((await call(denied, "GET", "/api/lists")).status).toBe(403);
  });

  it("answers schema errors with common.invalidRequest", async () => {
    const listId = id();
    const bad: [string, string, unknown][] = [
      ["PUT", "lists/not-a-uuid", { kind: "wishlist", name: "x" }],
      ["PUT", `lists/${listId}`, { kind: "poem", name: "x" }],
      ["PUT", `lists/${listId}`, { kind: "wishlist", name: 5 }],
      ["PUT", `lists/${listId}`, { kind: "wishlist", name: "x", color: "red" }],
      ["PUT", `groups/${id()}`, { listId: "x", name: "g" }],
      ["PUT", `groups/${id()}`, { listId, name: "g", schedule: "monthly" }],
      ["PUT", `items/${id()}`, { listId, title: "x", status: "finished" }],
      ["PUT", `items/${id()}`, { listId, title: "x", priceCents: "veel" }],
      ["PUT", `items/${id()}`, { listId, title: "x", groupId: 3 }],
      ["PUT", `options/${id()}`, { itemId: listId, title: "x", verdict: "maybe" }],
      ["PUT", `runs/${id()}`, { listId, finished: "yes" }],
      ["PUT", `runs/${listId}/checks`, { itemId: listId, day: "", checked: "yes" }],
      ["PUT", `runs/${listId}/checks`, { itemId: listId, day: "" }],
      ["DELETE", `people/${listId}`, undefined],
      ["POST", `people/${listId}/restore`, undefined],
      ["DELETE", "lists/abc", undefined],
    ];
    for (const [method, path, body] of bad) {
      expect(await errorKey(await call(admin, method, `/api/lists/${path}`, body), 400)).toBe("common.invalidRequest");
    }
  });

  it("strips unknown fields instead of applying them", async () => {
    const created = await json<SList>(
      await put(admin, `lists/${id()}`, { kind: "wishlist", name: "x", userId: 99, deletedAt: "now" }),
    );
    expect(Object.keys(created).sort()).toEqual(["color", "icon", "id", "kind", "name", "position", "style"]);
    expect((await json<ListsSnapshot>(await call(admin, "GET", "/api/lists"))).lists.length).toBe(1);
  });

  it("creates, patches and snapshots every entity", async () => {
    const list = await newList(admin);
    expect(list).toMatchObject({ kind: "wishlist", style: null, name: "Voorbeeld" });
    const groupId = id();
    const group = await json<{ id: string }>(
      await put(admin, `groups/${groupId}`, { listId: list.id, name: "Voor mij" }),
    );
    const item = await json<ListItem>(
      await put(admin, `items/${id()}`, {
        listId: list.id,
        groupId,
        title: "Lamp",
        priceCents: 3000,
        priceMaxCents: 8000,
      }),
    );
    const option = await json<ListOption>(
      await put(admin, `options/${id()}`, { itemId: item.id, title: "Model A", verdict: "chosen" }),
    );
    const patched = await json<ListItem>(await put(admin, `items/${item.id}`, { status: "done" }));
    expect(patched.doneAt).not.toBeNull();
    const snapshot = await json<ListsSnapshot>(await call(admin, "GET", "/api/lists"));
    expect(snapshot.lists.map((l) => l.id)).toEqual([list.id]);
    expect(snapshot.groups.map((g) => g.id)).toEqual([group.id]);
    expect(snapshot.items[0]).toMatchObject({ id: item.id, groupId, priceMaxCents: 8000 });
    expect(snapshot.items[0].options[0]).toMatchObject({ id: option.id, verdict: "chosen" });
    expect(await json(await put(admin, `lists/${list.id}`, { kind: "wishlist", name: "Voorbeeld" }))).toEqual(list);
  });

  it("answers contract errors with their keys", async () => {
    const list = await newList(admin);
    expect(await errorKey(await put(admin, `lists/${id()}`, { name: "x" }), 400)).toBe("lists.createIncomplete");
    expect(await errorKey(await put(admin, `lists/${list.id}`, { kind: "checklist" }), 400)).toBe(
      "lists.kindImmutable",
    );
    expect(await errorKey(await put(admin, `items/${id()}`, { listId: list.id, title: " " }), 400)).toBe(
      "lists.titleRequired",
    );
    expect(
      await errorKey(await put(admin, `items/${id()}`, { listId: list.id, title: "x", url: "mailto:a@b.c" }), 400),
    ).toBe("lists.invalidUrl");
    expect(await errorKey(await put(admin, `items/${id()}`, { listId: id(), title: "x" }), 404)).toBe(
      "lists.listNotFound",
    );
  });

  it("keeps every entity private between users, also when creating with a taken id", async () => {
    const list = await newList(admin, "checklist");
    const groupId = id();
    await put(admin, `groups/${groupId}`, { listId: list.id, name: "G" });
    const item = await newItem(admin, list.id);
    const optionId = id();
    await put(admin, `options/${optionId}`, { itemId: item.id, title: "O" });
    const runId = id();
    await put(admin, `runs/${runId}`, { listId: list.id });
    const attempts: [string, string, unknown, string][] = [
      ["PUT", `lists/${list.id}`, { kind: "wishlist", name: "x" }, "lists.listNotFound"],
      ["PUT", `groups/${groupId}`, { listId: list.id, name: "x" }, "lists.groupNotFound"],
      ["PUT", `items/${item.id}`, { listId: list.id, title: "x" }, "lists.itemNotFound"],
      ["PUT", `options/${optionId}`, { itemId: item.id, title: "x" }, "lists.optionNotFound"],
      ["PUT", `runs/${runId}`, { listId: list.id }, "lists.runNotFound"],
      ["PUT", `runs/${runId}/checks`, { itemId: item.id, day: "", checked: true }, "lists.runNotFound"],
      ["DELETE", `lists/${list.id}`, undefined, "lists.listNotFound"],
      ["DELETE", `groups/${groupId}`, undefined, "lists.groupNotFound"],
      ["DELETE", `items/${item.id}`, undefined, "lists.itemNotFound"],
      ["DELETE", `options/${optionId}`, undefined, "lists.optionNotFound"],
      ["DELETE", `runs/${runId}`, undefined, "lists.runNotFound"],
      ["POST", `lists/${list.id}/restore`, undefined, "lists.listNotFound"],
      ["POST", `items/${item.id}/restore`, undefined, "lists.itemNotFound"],
      ["POST", `items/${item.id}/preview`, undefined, "lists.itemNotFound"],
      ["POST", `options/${optionId}/preview`, undefined, "lists.optionNotFound"],
      ["DELETE", `items/${item.id}/image`, undefined, "lists.itemNotFound"],
      ["DELETE", `options/${optionId}/image`, undefined, "lists.optionNotFound"],
    ];
    for (const [method, path, body, key] of attempts) {
      expect(await errorKey(await call(tester, method, `/api/lists/${path}`, body), 404)).toBe(key);
    }
    expect(await errorKey(await upload(tester, `/api/lists/items/${item.id}/image`, pngForm(), "file"), 404)).toBe(
      "lists.itemNotFound",
    );
    expect(await errorKey(await upload(tester, `/api/lists/options/${optionId}/image`, pngForm(), "file"), 404)).toBe(
      "lists.optionNotFound",
    );
    const mine = await json<ListsSnapshot>(await call(tester, "GET", "/api/lists"));
    expect(mine).toEqual({ lists: [], groups: [], items: [], runs: [] });
    const theirs = await json<ListsSnapshot>(await call(admin, "GET", "/api/lists"));
    expect(theirs.lists[0].name).toBe("Voorbeeld");
    expect(theirs.items.length).toBe(1);
  });

  it("deletes and restores through the routes, hiding children of deleted parents", async () => {
    const list = await newList(admin);
    const item = await newItem(admin, list.id);
    expect(await json(await call(admin, "DELETE", `/api/lists/lists/${list.id}`))).toEqual({ success: true });
    expect(await json(await call(admin, "DELETE", `/api/lists/lists/${list.id}`))).toEqual({ success: true });
    expect(await json(await call(admin, "GET", "/api/lists"))).toEqual({ lists: [], groups: [], items: [], runs: [] });
    expect(await json(await call(admin, "POST", `/api/lists/lists/${list.id}/restore`))).toEqual(list);
    expect((await json<ListsSnapshot>(await call(admin, "GET", "/api/lists"))).items.map((i) => i.id)).toEqual([
      item.id,
    ]);
    await call(admin, "DELETE", `/api/lists/items/${item.id}`);
    expect(await json<ListItem>(await call(admin, "POST", `/api/lists/items/${item.id}/restore`))).toMatchObject({
      id: item.id,
    });
  });

  it("runs the checklist lifecycle", async () => {
    const list = await newList(admin, "checklist");
    const item = await newItem(admin, list.id);
    const runId = id();
    await json(await put(admin, `runs/${runId}`, { listId: list.id, title: "Klant A" }));
    expect(await errorKey(await put(admin, `runs/${id()}`, { listId: list.id }), 409)).toBe("lists.runOpen");
    const checked = await json<ListRun>(
      await put(admin, `runs/${runId}/checks`, { itemId: item.id, day: "", checked: true }),
    );
    expect(checked.checks).toEqual([{ itemId: item.id, day: "" }]);
    expect(
      await errorKey(
        await put(admin, `runs/${runId}/checks`, { itemId: item.id, day: "2026-01-05", checked: true }),
        400,
      ),
    ).toBe("lists.invalidDay");
    const finished = await json<ListRun>(await put(admin, `runs/${runId}`, { finished: true }));
    expect(finished.snapshot).toEqual([{ name: null, items: [{ title: "Item", checked: true }] }]);
    expect(
      await errorKey(await put(admin, `runs/${runId}/checks`, { itemId: item.id, day: "", checked: false }), 409),
    ).toBe("lists.runFinished");
    const reopened = await json<ListRun>(await put(admin, `runs/${runId}`, { finished: false }));
    expect(reopened).toMatchObject({ finishedAt: null, snapshot: null });
  });

  it("uploads, serves only to the owner, replaces and removes images", async () => {
    const list = await newList(admin);
    const item = await newItem(admin, list.id);
    const first = await json<ListItem>(await upload(admin, `/api/lists/items/${item.id}/image`, pngForm(), "file"));
    expect(first.imageUrl).toMatch(/^\/api\/uploads\/list_/);
    expect((await call(admin, "GET", first.imageUrl ?? "")).status).toBe(200);
    expect((await call(tester, "GET", first.imageUrl ?? "")).status).toBe(404);
    expect((await call("", "GET", first.imageUrl ?? "")).status).toBe(401);
    const second = await json<ListItem>(
      await upload(admin, `/api/lists/items/${item.id}/image`, pngForm("b.png"), "file"),
    );
    expect((await call(admin, "GET", first.imageUrl ?? "")).status).toBe(404);
    expect((await call(admin, "GET", second.imageUrl ?? "")).status).toBe(200);
    const option = await json<ListOption>(await put(admin, `options/${id()}`, { itemId: item.id, title: "O" }));
    const withImage = await json<ListOption>(
      await upload(admin, `/api/lists/options/${option.id}/image`, pngForm(), "file"),
    );
    expect((await call(tester, "GET", withImage.imageUrl ?? "")).status).toBe(404);
    expect(
      (await json<ListOption>(await call(admin, "DELETE", `/api/lists/options/${option.id}/image`))).imageUrl,
    ).toBeNull();
    expect(
      (await json<ListItem>(await call(admin, "DELETE", `/api/lists/items/${item.id}/image`))).imageUrl,
    ).toBeNull();
    expect((await call(admin, "GET", second.imageUrl ?? "")).status).toBe(404);
    const text = new File(["x"], "n.txt", { type: "text/plain" });
    expect(await errorKey(await upload(admin, `/api/lists/items/${item.id}/image`, [text], "file"), 400)).toBe(
      "upload.typeNotAllowed",
    );
    expect((await upload(admin, `/api/lists/items/${item.id}/image`, pngForm(), "wrong")).status).toBe(400);
  });

  it("refuses a preview for a private address and for an item without a link", async () => {
    const list = await newList(admin);
    const local = await json<ListItem>(
      await put(admin, `items/${id()}`, { listId: list.id, title: "x", url: "http://127.0.0.1/" }),
    );
    expect(await errorKey(await call(admin, "POST", `/api/lists/items/${local.id}/preview`), 502)).toBe(
      "lists.previewFailed",
    );
    const bare = await json<ListItem>(await put(admin, `items/${id()}`, { listId: list.id, title: "y" }));
    expect(await errorKey(await call(admin, "POST", `/api/lists/items/${bare.id}/preview`), 400)).toBe(
      "lists.previewNeedsUrl",
    );
    const option = await json<ListOption>(
      await put(admin, `options/${id()}`, { itemId: bare.id, title: "o", url: "http://10.0.0.1/" }),
    );
    expect(await errorKey(await call(admin, "POST", `/api/lists/options/${option.id}/preview`), 502)).toBe(
      "lists.previewFailed",
    );
  });
});
