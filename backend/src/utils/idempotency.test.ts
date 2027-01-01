import { beforeAll, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import db from "../db/client";
import { handledRequests } from "../db/schema";
import { app } from "../index";
import { setupTestDb } from "../test-utils";
import { call, login } from "../test-http";

function post(cookie: string, path: string, body: unknown, key: string) {
  return app.handle(
    new Request(`http://localhost${path}`, {
      method: "POST",
      headers: { Cookie: cookie, "Content-Type": "application/json", "Idempotency-Key": key },
      body: JSON.stringify(body),
    }),
  );
}

const open = async (cookie: string) =>
  ((await (await call(cookie, "GET", "/api/todo")).json()) as { tasks: { title: string }[] }).tasks;

describe("idempotency", () => {
  let cookie: string;

  beforeAll(async () => {
    await setupTestDb();
    cookie = await login();
  });

  it("carries out a request with the same key once and repeats its answer", async () => {
    const key = crypto.randomUUID();
    const first = await (await post(cookie, "/api/todo/tasks", { title: "Once" }, key)).json();
    const second = await post(cookie, "/api/todo/tasks", { title: "Once" }, key);
    expect(second.status).toBe(200);
    expect(await second.json()).toEqual(first);
    expect((await open(cookie)).filter((task) => task.title === "Once")).toHaveLength(1);
  });

  it("does not remember a refused request", async () => {
    const key = crypto.randomUUID();
    expect((await post(cookie, "/api/todo/tasks", { title: "" }, key)).status).toBe(400);
    expect((await post(cookie, "/api/todo/tasks", { title: "Better" }, key)).status).toBe(200);
  });

  it("keeps keys per user and per address", async () => {
    const key = crypto.randomUUID();
    await post(cookie, "/api/todo/tasks", { title: "Mine" }, key);
    const other = await login("tester");
    await post(other, "/api/todo/tasks", { title: "Theirs" }, key);
    expect((await open(other)).map((task) => task.title)).toContain("Theirs");
    const reused = await post(cookie, "/api/todo/categories", { name: "X", color: "teal" }, key);
    expect(reused.status).toBe(409);
  });

  it("answers a repeat only to someone who is logged in", async () => {
    const key = crypto.randomUUID();
    await post(cookie, "/api/todo/tasks", { title: "Private" }, key);
    expect((await post("", "/api/todo/tasks", { title: "Private" }, key)).status).toBe(401);
  });

  it("forgets old keys", async () => {
    const key = crypto.randomUUID();
    await post(cookie, "/api/todo/tasks", { title: "Old" }, key);
    db.update(handledRequests).set({ createdAt: "2020-01-01T00:00:00.000Z" }).where(eq(handledRequests.key, key)).run();
    await post(cookie, "/api/todo/tasks", { title: "New" }, crypto.randomUUID());
    expect(db.select().from(handledRequests).where(eq(handledRequests.key, key)).get()).toBeUndefined();
  });
});
