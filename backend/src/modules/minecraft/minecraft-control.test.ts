import { afterEach, beforeEach, describe, expect, it, spyOn } from "bun:test";
import { eq } from "drizzle-orm";
import { mkdirSync, symlinkSync, utimesSync, writeFileSync } from "fs";
import { join } from "path";
import db from "../../db/client";
import { mc_player_sessions, mc_servers } from "../../db/schema/minecraft";
import { setupTestDb } from "../../test-utils";
import { MinecraftService } from "./index";
import { FIXTURE_DIR, fakeTmux, joinPlayer } from "./minecraft-test-utils";

const ALEX = "11111111-2222-3333-4444-555555555555";
const SAM = "66666666-2222-3333-4444-555555555555";
const SLUGS = ["survival", "survival-2"];

describe("Minecraft server control", () => {
  let minecraft: MinecraftService;
  let tmux: ReturnType<typeof fakeTmux>;

  beforeEach(async () => {
    await setupTestDb();
    minecraft = new MinecraftService();
    tmux = fakeTmux();
    for (const slug of SLUGS) {
      const serverDir = join(FIXTURE_DIR, slug);
      mkdirSync(join(serverDir, "logs"), { recursive: true });
      writeFileSync(join(serverDir, "logs", "latest.log"), "");
      db.insert(mc_servers)
        .values({ slug, displayName: slug, engine: "vanilla", mcVersion: "1.21.1", serverDir })
        .run();
    }
  });

  afterEach(() => {
    tmux.restore();
    for (const slug of SLUGS) db.delete(mc_servers).where(eq(mc_servers.slug, slug)).run();
  });

  const online = (slug: string) => minecraft.players.getOnline(slug).map((p) => p.playerName);
  const ping = (onlineCount: number, players: string[] = []) =>
    spyOn(minecraft.properties, "ping").mockResolvedValue({ online: true, onlineCount, maxCount: 20, players });

  it("leaves a running server alone when it is started again", async () => {
    await minecraft.lifecycle.startServer("survival");
    joinPlayer(minecraft, "survival", "Alex", ALEX);
    expect(await minecraft.lifecycle.startServer("survival")).toEqual({ ok: true });
    expect(tmux.launched).toEqual(["mc-survival"]);
    expect(online("survival")).toEqual(["Alex"]);
  });

  it("does not confuse a server with another one whose name starts the same", async () => {
    await minecraft.lifecycle.startServer("survival-2");
    expect(minecraft.lifecycle.isRunning("survival")).toBe(false);
    await minecraft.lifecycle.sendCommand("survival", "say hi");
    expect(tmux.received).toEqual([]);
    await minecraft.lifecycle.startServer("survival");
    expect([...tmux.sessions].sort()).toEqual(["mc-survival", "mc-survival-2"]);
  });

  it("starts only after a stop that is still in progress has finished", async () => {
    await minecraft.lifecycle.startServer("survival");
    const stopping = minecraft.lifecycle.stopServer("survival");
    const starting = minecraft.lifecycle.startServer("survival");
    await stopping;
    expect(tmux.launched).toHaveLength(1);
    await starting;
    expect(tmux.launched).toHaveLength(2);
    expect(tmux.sessions.has("mc-survival")).toBe(true);
  });

  it("keeps working after a failed start", async () => {
    const dirs = spyOn(minecraft.dirs, "ensureDatapacksDir").mockRejectedValueOnce(new Error("disk full"));
    await expect(minecraft.lifecycle.startServer("survival")).rejects.toThrow("disk full");
    dirs.mockRestore();
    await minecraft.lifecycle.startServer("survival");
    expect(minecraft.lifecycle.isRunning("survival")).toBe(true);
  });

  it("ends sessions left open by a crash at the last log activity", async () => {
    joinPlayer(minecraft, "survival", "Alex", ALEX);
    const { serverId, serverDir } = minecraft.servers.get("survival");
    const hour = 3600_000;
    db.update(mc_player_sessions)
      .set({ joinedAt: new Date(Date.now() - 10 * hour).toISOString() })
      .where(eq(mc_player_sessions.serverId, serverId))
      .run();
    const crashed = new Date(Date.now() - 9 * hour);
    utimesSync(join(serverDir, "logs", "latest.log"), crashed, crashed);

    await minecraft.lifecycle.startServer("survival");
    expect(online("survival")).toEqual([]);
    const [alex] = (await minecraft.players.list("survival")).history;
    expect(alex.totalPlaytime).toBeGreaterThanOrEqual(3599);
    expect(alex.totalPlaytime).toBeLessThanOrEqual(3601);
  });

  it("never idles out a server that reports players the log never showed", async () => {
    await minecraft.lifecycle.startServer("survival");
    ping(1);
    minecraft.idle.markEmpty("survival", 0);
    await minecraft.idle.check();
    expect(minecraft.lifecycle.isRunning("survival")).toBe(true);
    expect(minecraft.idle.getEmptySince("survival")).toBeNull();
  });

  it("closes ghost sessions the server does not report, but not a player who just joined", async () => {
    await minecraft.lifecycle.startServer("survival");
    joinPlayer(minecraft, "survival", "Alex", ALEX);
    db.update(mc_player_sessions)
      .set({ joinedAt: new Date(Date.now() - 60_000).toISOString() })
      .run();
    joinPlayer(minecraft, "survival", "Sam", SAM);
    ping(0);
    await minecraft.idle.check();
    expect(online("survival")).toEqual(["Sam"]);
  });

  it("picks up known players who joined while the backend was down", async () => {
    await minecraft.lifecycle.startServer("survival");
    joinPlayer(minecraft, "survival", "Alex", ALEX);
    const { serverId } = minecraft.servers.get("survival");
    minecraft.players.closeOpenSessions(serverId, { leftAt: new Date(Date.now() - 60_000) });
    db.update(mc_player_sessions)
      .set({ leftAt: new Date(Date.now() - 60_000).toISOString() })
      .run();
    ping(1, ["Alex"]);
    await minecraft.idle.check();
    expect(online("survival")).toEqual(["Alex"]);
  });

  it("ignores refused logins and chat that looks like a server message", () => {
    const say = (line: string) => minecraft.players.parseEvent("survival", line);
    say(`[12:00:00] [User Authenticator #1/INFO]: UUID of player Alex is ${ALEX}`);
    say("[12:00:00] [Server thread/INFO]: Alex (/203.0.113.5:51234) lost connection: You are not whitelisted!");
    expect(online("survival")).toEqual([]);

    say("[12:00:05] [Server thread/INFO]: Alex (formerly known as Al) joined the game");
    joinPlayer(minecraft, "survival", "Sam", SAM);
    for (const chat of [
      "<Sam> Alex left the game",
      "[Not Secure] <Sam> Alex left the game",
      "[Sam] Alex left the game",
      "[Server] Alex left the game",
      "[Not Secure] [Server] Alex left the game",
    ]) {
      say(`[12:00:10] [Server thread/INFO]: ${chat}`);
    }
    expect(online("survival")).toEqual(["Alex", "Sam"]);
    say("[12:00:20] [Server thread/INFO] (Minecraft) Alex left the game");
    expect(online("survival")).toEqual(["Sam"]);
  });
});

describe.skipIf(process.platform !== "linux")("Minecraft processes", () => {
  it("matches only java processes that run in the server directory", async () => {
    const dir = join(FIXTURE_DIR, "processes");
    const link = join(FIXTURE_DIR, "processes-link");
    mkdirSync(join(dir, "logs"), { recursive: true });
    symlinkSync(dir, link);
    symlinkSync(process.execPath, join(dir, "java"));
    const java = Bun.spawn([join(dir, "java"), "-e", "await Bun.sleep(30_000)"], { cwd: dir });
    const shell = Bun.spawn(["sleep", "30"], { cwd: dir });
    const tail = Bun.spawn(["tail", "-F", join(dir, "logs", "latest.log")], { stdout: "ignore", stderr: "ignore" });
    try {
      await Bun.sleep(50);
      const { processes } = new MinecraftService();
      expect(processes.findPids(dir)).toEqual([java.pid]);
      expect(processes.findPids(link)).toEqual([java.pid]);
      expect(java.exitCode).toBeNull();
    } finally {
      for (const proc of [java, shell, tail]) proc.kill();
    }
  });
});
