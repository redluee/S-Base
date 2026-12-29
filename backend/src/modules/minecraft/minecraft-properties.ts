import { readFile, writeFile } from "fs/promises";
import { brokenPropertyLimit, defaultMotd, liveCommands } from "../../shared/minecraft";
import { ValidationError } from "../../utils/errors";
import type { MinecraftService } from "./index";
import { propertiesPath } from "./server-layout";
import { LOCALHOST, pingMinecraftServer } from "./server-ping";
import { mergeProperties, readPropertiesFile, serverPort } from "./server-properties";

export type PropertyChanges = Record<string, string | null>;

export class MinecraftProperties {
  constructor(private readonly parts: Pick<MinecraftService, "lifecycle" | "servers">) {}

  read(slug: string) {
    return readPropertiesFile(this.parts.servers.get(slug).serverDir);
  }

  async ping(slug: string) {
    return pingMinecraftServer(LOCALHOST, serverPort(await this.read(slug)));
  }

  async update(slug: string, props: PropertyChanges) {
    const current = await this.read(slug);
    for (const [key, value] of Object.entries(props)) {
      const limits = value === null || value === current[key] ? null : brokenPropertyLimit(key, value);
      if (limits) throw new ValidationError("minecraft.propertyOutOfRange", { property: key, ...limits });
    }
    await this.write(slug, props);
    return { ok: true };
  }

  async write(slug: string, props: PropertyChanges, srvDir?: string) {
    for (const [key, value] of Object.entries(props)) {
      if (!key.trim() || /[=\r\n]/.test(key) || /[\r\n]/.test(value ?? "")) {
        throw new ValidationError("minecraft.invalidProperty", { property: key });
      }
    }
    const path = propertiesPath(srvDir || this.parts.servers.get(slug).serverDir);
    const existing = await readFile(path, "utf-8").catch(() => "");
    await writeFile(path, mergeProperties(existing, props));

    if (this.parts.lifecycle.isRunning(slug)) {
      await this.applyLive(slug, props);
    }
  }

  private async applyLive(slug: string, props: PropertyChanges) {
    const present = Object.fromEntries(Object.entries(props).filter((e): e is [string, string] => e[1] !== null));
    for (const command of liveCommands(present)) await this.parts.lifecycle.sendCommand(slug, command);
  }

  defaults(serverName: string) {
    return {
      "server-name": serverName,
      motd: defaultMotd(serverName),
      "enforce-secure-profile": "false",
    };
  }
}
