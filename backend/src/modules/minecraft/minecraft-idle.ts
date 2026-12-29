import type { MinecraftService } from "./index";
import type { ServerRow } from "./minecraft-servers";

const DEFAULT_AUTO_SHUTDOWN_MINUTES = 15;
const DEFAULT_IDLE_CHECK_INTERVAL_MS = 15000;

export class MinecraftIdle {
  autoShutdownMinutes: number = Number(process.env.MC_EMPTY_SHUTDOWN_MINUTES) || DEFAULT_AUTO_SHUTDOWN_MINUTES;
  private readonly emptySince = new Map<string, number>();
  private interval: ReturnType<typeof setInterval> | null = null;
  private checking = false;

  constructor(private readonly parts: Pick<MinecraftService, "lifecycle" | "players" | "properties" | "servers">) {}

  start(intervalMs = DEFAULT_IDLE_CHECK_INTERVAL_MS) {
    if (this.interval) return;
    this.interval = setInterval(() => {
      if (this.checking) return;
      this.checking = true;
      void this.check().finally(() => {
        this.checking = false;
      });
    }, intervalMs);
  }

  stop() {
    if (this.interval) {
      clearInterval(this.interval);
      this.interval = null;
    }
  }

  getEmptySince(slug: string): number | null {
    return this.emptySince.get(slug) ?? null;
  }

  markEmpty(slug: string, timestamp = Date.now()) {
    this.emptySince.set(slug, timestamp);
  }

  clearEmpty(slug: string) {
    this.emptySince.delete(slug);
  }

  async check() {
    for (const server of this.parts.servers.rows()) {
      try {
        await this.checkServer(server);
      } catch (err) {
        console.error(`[Minecraft] Idle check for "${server.slug}" failed:`, err);
      }
    }
  }

  private async checkServer(server: ServerRow) {
    const { slug } = server;
    if (!this.parts.lifecycle.isRunning(slug)) {
      this.clearEmpty(slug);
      this.parts.lifecycle.closeStaleSessions(slug);
      return;
    }
    if ((await this.countPlayers(server)) > 0) {
      this.clearEmpty(slug);
      return;
    }
    const now = Date.now();
    const since = this.emptySince.get(slug);
    if (since === undefined) {
      this.markEmpty(slug, now);
    } else if (now - since >= Math.max(1, this.autoShutdownMinutes) * 60 * 1000) {
      console.log(
        `[Minecraft] Server "${slug}" auto-stopping: no players online for ${this.autoShutdownMinutes} minutes.`,
      );
      this.clearEmpty(slug);
      await this.parts.lifecycle.stopServer(slug);
    }
  }

  private async countPlayers({ slug, serverId }: ServerRow): Promise<number> {
    const ping = await this.parts.properties.ping(slug);
    if (ping) this.parts.players.reconcile(serverId, ping);
    return Math.max(ping?.onlineCount ?? 0, this.parts.players.getOnline(slug).length);
  }
}
