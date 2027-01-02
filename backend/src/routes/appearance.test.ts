import { beforeEach, describe, expect, it } from "bun:test";
import { eq } from "drizzle-orm";
import { hashPassword } from "../auth";
import db from "../db/client";
import { users } from "../db/schema";
import { type Appearance, DEFAULT_APPEARANCE } from "../shared/appearance";
import { call, login } from "../test-http";
import { setupTestDb } from "../test-utils";

const USERNAMES = ["appearance-one", "appearance-two"] as const;
const PATH = "/api/appearance";

const read = async (session: string) => (await (await call(session, "GET", PATH)).json()) as Appearance;

describe("appearance", () => {
  beforeEach(async () => {
    await setupTestDb();
    for (const username of USERNAMES) {
      db.delete(users).where(eq(users.username, username)).run();
      db.insert(users)
        .values({ username, pswdHash: await hashPassword(username) })
        .run();
    }
  });

  it("requires a login", async () => {
    expect((await call("", "GET", PATH)).status).toBe(401);
    expect((await call("", "PATCH", PATH, { theme: "light" })).status).toBe(401);
  });

  it("starts with the standard look", async () => {
    expect(await read(await login(USERNAMES[0]))).toEqual(DEFAULT_APPEARANCE);
  });

  it("changes only what was sent, for this user only", async () => {
    const session = await login(USERNAMES[0]);
    await call(session, "PATCH", PATH, { theme: "light" });
    await call(session, "PATCH", PATH, { accents: { finance: "#ff6b5e", app: "#5b9dff" } });
    const answer = await call(session, "PATCH", PATH, { accents: { finance: null, todo: "#fe97b0" } });
    const expected: Appearance = { theme: "light", accents: { app: "#5b9dff", todo: "#fe97b0" } };
    expect((await answer.json()) as Appearance).toEqual(expected);
    expect(await read(session)).toEqual(expected);
    expect(await read(await login(USERNAMES[1]))).toEqual(DEFAULT_APPEARANCE);
  });

  it("refuses what is not a colour, a theme or a module", async () => {
    const session = await login(USERNAMES[0]);
    for (const body of [
      { theme: "sepia" },
      { accents: { finance: "red" } },
      { accents: { finance: "#FFF" } },
      { accents: { finance: "#ffffff;}" } },
    ]) {
      expect((await call(session, "PATCH", PATH, body)).status).toBe(400);
    }
    await call(session, "PATCH", PATH, { accents: { nowhere: "#ffffff" } });
    expect(await read(session)).toEqual(DEFAULT_APPEARANCE);
  });
});
