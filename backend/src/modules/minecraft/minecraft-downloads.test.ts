import { afterAll, afterEach, beforeEach, describe, expect, it, spyOn } from "bun:test";
import { mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from "fs";
import { tmpdir } from "os";
import { join } from "path";
import { MinecraftDownloads } from "./minecraft-downloads";

describe("minecraft downloads", () => {
  const fetchMock = spyOn(globalThis, "fetch");
  const answer = (reply: (url: string) => Response) =>
    fetchMock.mockImplementation(Object.assign(async (url: unknown) => reply(String(url)), { preconnect: () => {} }));
  const interrupted = () =>
    new Response(
      new ReadableStream({
        start(controller) {
          controller.enqueue(new TextEncoder().encode("half"));
          controller.error(new Error("connection reset"));
        },
      }),
    );
  let dir = "";

  beforeEach(() => {
    dir = mkdtempSync(join(tmpdir(), "mc-downloads-"));
  });

  afterEach(() => {
    rmSync(dir, { recursive: true, force: true });
    fetchMock.mockReset();
  });

  afterAll(() => fetchMock.mockRestore());

  function mojang(jar: () => Response) {
    answer((url) => {
      if (url.includes("version_manifest")) {
        return Response.json({
          versions: [{ id: "1.21", type: "release", url: "https://example.com/1.21.json" }],
        });
      }
      if (url.endsWith("1.21.json")) {
        return Response.json({ downloads: { server: { url: "https://example.com/server.jar" } } });
      }
      return jar();
    });
  }

  it("installs the server file of the chosen version", async () => {
    mojang(() => new Response("jar"));
    await new MinecraftDownloads().installJar("vanilla", "1.21", dir);
    expect(readFileSync(join(dir, "server.jar"), "utf-8")).toBe("jar");
    await expect(new MinecraftDownloads().installJar("vanilla", "9.9", dir)).rejects.toMatchObject({
      status: 400,
      key: "minecraft.versionNotFound",
    });
  });

  it("keeps the old file when the connection breaks halfway", async () => {
    writeFileSync(join(dir, "server.jar"), "old");
    mojang(interrupted);
    await expect(new MinecraftDownloads().installJar("vanilla", "1.21", dir)).rejects.toMatchObject({
      status: 502,
      key: "minecraft.downloadFailed",
    });
    expect(readFileSync(join(dir, "server.jar"), "utf-8")).toBe("old");
    expect(readdirSync(dir)).toEqual(["server.jar"]);
  });
});
