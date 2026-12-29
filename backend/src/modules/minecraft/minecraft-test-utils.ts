import { spyOn } from "bun:test";
import { writeFileSync } from "node:fs";
import { join } from "path";
import type { MinecraftService } from "./index";
import { BASE_DIR } from "./paths";

export const FIXTURE_DIR = join(BASE_DIR, "fixtures");

const noProcess = { exitCode: 1, stdout: Buffer.alloc(0), stderr: Buffer.alloc(0) } as ReturnType<typeof Bun.spawnSync>;
const FABRIC_ARGS = ["server", "-mcversion", "1.21.1", "-loader", "0.16.0", "-downloadMinecraft"];

export function mockExternalCalls(): () => void {
  const fetchMock = spyOn(globalThis, "fetch").mockImplementation((async (input: string | URL | Request) => {
    const url = String(input);
    if (url === "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json") {
      return Response.json({
        versions: [
          { id: "1.21.1", type: "release", url: "https://example.com/version.json" },
          { id: "24w33a", type: "snapshot" },
          { id: "1.21", type: "release" },
        ],
      });
    }
    if (url === "https://example.com/version.json") {
      return Response.json({ downloads: { server: { url: "https://example.com/server.jar" } } });
    }
    if (url === "https://meta.fabricmc.net/v2/versions/loader/1.21.1") {
      return Response.json([{ loader: { stable: true, version: "0.16.0" } }]);
    }
    if (url === "https://meta.fabricmc.net/v2/versions/installer") {
      return Response.json([{ stable: true, url: "https://example.com/installer.jar" }]);
    }
    if (url === "https://example.com/server.jar" || url === "https://example.com/installer.jar") {
      return new Response("test jar bytes");
    }
    throw new Error(`Unexpected test URL: ${url}`);
  }) as unknown as typeof fetch);
  const spawnSyncMock = spyOn(Bun, "spawnSync").mockImplementation(((command: string[]) => {
    if (Array.isArray(command) && command[0] === "tmux" && command[1] === "has-session") return noProcess;
    throw new Error(`Unexpected test command: ${String(command)}`);
  }) as unknown as typeof Bun.spawnSync);
  const spawnMock = spyOn(Bun, "spawn").mockImplementation(((command: string[], options?: { cwd?: string }) => {
    const cwd = String(options?.cwd);
    const expected = ["java", "-jar", join(cwd, "fabric-installer.jar"), ...FABRIC_ARGS];
    if (!Array.isArray(command) || command.join(" ") !== expected.join(" ")) {
      throw new Error(`Unexpected test command: ${String(command)}`);
    }
    writeFileSync(join(cwd, "fabric-server-launch.jar"), "test fabric jar");
    return { stdout: new Blob([]).stream(), stderr: new Blob([]).stream(), exited: Promise.resolve(0) };
  }) as unknown as typeof Bun.spawn);
  return () => {
    fetchMock.mockRestore();
    spawnSyncMock.mockRestore();
    spawnMock.mockRestore();
  };
}

export function joinPlayer(minecraft: MinecraftService, slug: string, name: string, uuid: string) {
  minecraft.players.parseEvent(slug, `[12:00:00] [User Authenticator #1/INFO]: UUID of player ${name} is ${uuid}`);
  minecraft.players.parseEvent(slug, `[12:00:01] [Server thread/INFO]: ${name} joined the game`);
}

type SpawnResult = ReturnType<typeof Bun.spawnSync>;

export function fakeTmux() {
  const sessions = new Set<string>();
  const launched: string[] = [];
  const received: [string, string][] = [];
  const resolveTarget = (target: string) => {
    const name = target.replace(/^=/, "").replace(/:$/, "");
    return [...sessions].find((s) => (target.startsWith("=") ? s === name : s.startsWith(name)));
  };
  const result = (ok: boolean) =>
    ({ exitCode: ok ? 0 : 1, stdout: Buffer.alloc(0), stderr: Buffer.alloc(0) }) as unknown as SpawnResult;
  const syncMock = spyOn(Bun, "spawnSync").mockImplementation(((command: string[]) => {
    const [bin, action] = command;
    if (bin !== "tmux") throw new Error(`Unexpected test command: ${String(command)}`);
    if (action === "new-session") {
      const name = command[command.indexOf("-s") + 1];
      sessions.add(name);
      launched.push(name);
      return result(true);
    }
    const session = resolveTarget(command[command.indexOf("-t") + 1]);
    if (!session) return result(false);
    if (action === "kill-session") sessions.delete(session);
    if (action === "send-keys") {
      const keys = command[command.length - 2];
      received.push([session, keys]);
      if (keys === "stop") setTimeout(() => sessions.delete(session), 50);
    }
    return result(true);
  }) as unknown as typeof Bun.spawnSync);
  const spawnMock = spyOn(Bun, "spawn").mockImplementation(((command: string[]) => {
    if (command[0] !== "tail") throw new Error(`Unexpected test command: ${String(command)}`);
    return { stdout: new Blob([]).stream(), kill: () => {} };
  }) as unknown as typeof Bun.spawn);
  return {
    sessions,
    launched,
    received,
    restore: () => {
      syncMock.mockRestore();
      spawnMock.mockRestore();
    },
  };
}
