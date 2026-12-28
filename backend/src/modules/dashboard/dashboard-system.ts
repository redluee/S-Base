import { cpus, freemem, loadavg, totalmem, uptime } from "os";
import type { DashboardMinecraft, DashboardPulse } from "../../types/dashboard";
import type { MinecraftService } from "../minecraft";
import type { PulseService } from "../pulse";

const percent = (share: number) => Math.round(Math.min(1, Math.max(0, share)) * 100);

export class DashboardSystem {
  constructor(
    private readonly minecraftService: MinecraftService,
    private readonly pulseService: PulseService,
  ) {}

  minecraft(userId: number, hasFullAccess: boolean): DashboardMinecraft {
    return {
      servers: this.minecraftService.servers
        .listForUser(userId, hasFullAccess)
        .map(({ slug, displayName, online }) => ({
          slug,
          name: displayName,
          online,
          players: online ? this.minecraftService.players.getOnline(slug).length : 0,
        }))
        .sort((a, b) => Number(b.online) - Number(a.online)),
    };
  }

  pulse(): DashboardPulse {
    const { totalUsers, pausedUsers } = this.pulseService.users.getStats();
    return {
      totalUsers,
      pausedUsers,
      memoryPercent: percent(1 - freemem() / totalmem()),
      loadPercent: percent(loadavg()[0] / Math.max(1, cpus().length)),
      uptimeSeconds: Math.round(uptime()),
    };
  }
}
