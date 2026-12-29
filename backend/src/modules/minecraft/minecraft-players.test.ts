import { describe, it, expect, beforeEach, afterEach } from "bun:test";
import { eq } from "drizzle-orm";
import { mkdir } from "fs/promises";
import { join } from "path";
import db from "../../db/client";
import { mc_servers } from "../../db/schema/minecraft";
import { setupTestDb } from "../../test-utils";
import { MinecraftService } from "./index";
import { FIXTURE_DIR, joinPlayer, mockExternalCalls } from "./minecraft-test-utils";

describe("Minecraft players", () => {
  let minecraft: MinecraftService;
  let restoreExternalCalls: () => void;
  const testDir = FIXTURE_DIR;

  beforeEach(async () => {
    await setupTestDb();
    minecraft = new MinecraftService();
    restoreExternalCalls = mockExternalCalls();
  });

  afterEach(() => restoreExternalCalls());

  it("handles player events, stats tracking, ban, and unban", async () => {
    const srvDir = join(testDir, "test-server-stats");
    await mkdir(srvDir, { recursive: true });

    db.insert(mc_servers)
      .values({
        slug: "test-server-stats",
        displayName: "Test Stats Server",
        engine: "vanilla",
        mcVersion: "1.21.1",
        serverDir: srvDir,
      })
      .run();

    const playerUuid = "12345678-1234-1234-1234-123456789abc";
    const playerName = "Steve";

    joinPlayer(minecraft, "test-server-stats", playerName, playerUuid);
    const playersJoined = await minecraft.players.list("test-server-stats");
    expect(playersJoined.online.length).toBe(1);
    expect(playersJoined.online[0].playerUuid).toBe(playerUuid);
    expect(playersJoined.online[0].playerName).toBe(playerName);

    joinPlayer(minecraft, "test-server-stats", playerName, playerUuid);
    const playersJoinedAgain = await minecraft.players.list("test-server-stats");
    expect(playersJoinedAgain.online.length).toBe(1);
    expect(playersJoinedAgain.online[0].playerName).toBe(playerName);

    minecraft.players.parseEvent("test-server-stats", `[20:28:58] [Server thread/INFO]: ${playerName} left the game`);
    const playersLeft = await minecraft.players.list("test-server-stats");
    expect(playersLeft.online.length).toBe(0);
    expect(playersLeft.history.length).toBe(1);
    expect(playersLeft.history[0].playerName).toBe(playerName);

    await minecraft.players.ban("test-server-stats", playerUuid, "Griefing");
    const playersBanned = await minecraft.players.list("test-server-stats");
    expect(playersBanned.banned?.length).toBe(1);
    expect(playersBanned.banned?.[0].name).toBe(playerName);

    await minecraft.players.unban("test-server-stats", playerUuid);
    const playersUnbanned = await minecraft.players.list("test-server-stats");
    expect(playersUnbanned.banned?.length).toBe(0);

    db.delete(mc_servers).where(eq(mc_servers.slug, "test-server-stats")).run();
  });

  it("follows players whose name is shown with a team prefix or suffix", async () => {
    const serverDir = join(testDir, "teams");
    db.insert(mc_servers)
      .values({ slug: "teams", displayName: "Teams", engine: "vanilla", mcVersion: "1.21.1", serverDir })
      .run();
    const log = (thread: string, message: string) =>
      minecraft.players.parseEvent("teams", `[12:00:00] [${thread}/INFO]: ${message}`);
    const online = () => minecraft.players.getOnline("teams").map((player) => player.playerName);

    log("User Authenticator #1", "UUID of player Steve is 00000000-0000-0000-0000-000000000001");
    log("User Authenticator #2", "UUID of player Alex is 00000000-0000-0000-0000-000000000002");
    log("Server thread", "[Red] Steve joined the game");
    expect(online()).toEqual(["Steve"]);
    log("Server thread", "Alex [VIP] joined the game");
    expect(online()).toEqual(["Steve", "Alex"]);

    log("Server thread", "<[Red] Steve> Alex left the game");
    log("Server thread", "[Not Secure] <Steve> Alex left the game");
    log("Server thread", "[Blue] Nobody left the game");
    expect(online()).toEqual(["Steve", "Alex"]);

    log("Server thread", "[Red] Steve left the game");
    expect(online()).toEqual(["Alex"]);
  });
});
