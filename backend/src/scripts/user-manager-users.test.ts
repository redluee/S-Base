import { beforeEach, describe, expect, it, spyOn } from "bun:test";
import { eq } from "drizzle-orm";
import { AuthService } from "../auth";
import db from "../db/client";
import { modules, users } from "../db/schema";
import { setupTestDb } from "../test-utils";
import { changePassword, createUser, selectModules, setPaused } from "./user-manager-users";

const IP = "203.0.113.20";

describe("user-manager users", () => {
  const auth = new AuthService();

  beforeEach(async () => {
    await setupTestDb();
    spyOn(console, "log").mockImplementation(() => {});
    db.delete(users).where(eq(users.username, "cli-user")).run();
  });

  it("selects modules by name, alias or id, and never by position", () => {
    const rows = [
      { moduleId: 2, moduleName: "recipes", moduleAlias: "Smaak Tracker", description: null },
      { moduleId: 1, moduleName: "workout", moduleAlias: null, description: null },
    ];
    const names = (selection?: string[]) => selectModules(rows, selection).map((m) => m.moduleName);
    expect(names()).toEqual(["recipes", "workout"]);
    expect(names(["All"])).toEqual(["recipes", "workout"]);
    expect(names([])).toEqual([]);
    expect(names(["none"])).toEqual([]);
    expect(names(["smaak tracker"])).toEqual(["recipes"]);
    expect(names(["1"])).toEqual(["workout"]);
    expect(selectModules([{ ...rows[0], moduleAlias: null }, rows[1]], [" workout", ""])).toEqual([rows[1]]);
  });

  it("creates a user with every module when asked for all", async () => {
    await createUser("cli-user", "correct horse", undefined, ["all"]);
    const { user } = await auth.login("cli-user", "correct horse", IP);
    expect(user.modules).toHaveLength(db.select().from(modules).all().length);
  });

  it("ends existing sessions when the password changes", async () => {
    await createUser("cli-user", "old password", undefined, []);
    const { sessionId } = await auth.login("cli-user", "old password", IP);
    await changePassword("cli-user", "new password");
    expect(() => auth.currentUser(sessionId)).toThrow(expect.objectContaining({ status: 401 }));
    expect((await auth.login("cli-user", "new password", IP)).user.username).toBe("cli-user");
  });

  it("pauses and unpauses a user", async () => {
    await createUser("cli-user", "some password", undefined, []);
    await setPaused("cli-user", true);
    await expect(auth.login("cli-user", "some password", IP)).rejects.toMatchObject({ key: "auth.accountPaused" });
    await setPaused("cli-user", false);
    expect((await auth.login("cli-user", "some password", IP)).user.username).toBe("cli-user");
  });
});
