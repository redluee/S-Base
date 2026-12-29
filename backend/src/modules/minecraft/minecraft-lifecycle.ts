import { statSync } from "fs";
import { ValidationError } from "../../utils/errors";
import type { MinecraftService } from "./index";
import { formatJavaLaunchCommand } from "./launch";
import { readLogTail } from "./log-tail";
import { latestLogPath, tmuxSession, tmuxTarget } from "./server-layout";
import { sanitizeCommand, validateSlug } from "./validation";

const GRACEFUL_STOP_MS = 20000;
const STOP_POLL_MS = 400;
const KILL_GRACE_MS = 8000;
const RESTART_PAUSE_MS = 1000;

function shutdownWarning(minutesLeft: number): string {
  return minutesLeft === 1
    ? "say [Server] Belangrijk: De server sluit af over 1 minuut! Sla je voortgang op."
    : `say [Server] Waarschuwing: Automatische serverafsluiting over ${minutesLeft} minuten!`;
}

const SHUTDOWN_NOTICE = "say [Server] De server wordt nu afgesloten...";

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

function lastLogActivity(serverDir: string): Date {
  try {
    return statSync(latestLogPath(serverDir)).mtime;
  } catch {
    return new Date();
  }
}

export class MinecraftLifecycle {
  private readonly trackingProcesses = new Map<string, ReturnType<typeof Bun.spawn>>();
  private readonly pending = new Map<string, Promise<unknown>>();

  constructor(private readonly parts: Pick<MinecraftService, "dirs" | "idle" | "players" | "processes" | "servers">) {}

  private exclusive<T>(slug: string, task: () => Promise<T>): Promise<T> {
    const run = (this.pending.get(slug) ?? Promise.resolve()).then(task);
    const settled = run
      .catch(() => {})
      .then(() => {
        if (this.pending.get(slug) === settled) this.pending.delete(slug);
      });
    this.pending.set(slug, settled);
    return run;
  }

  private tmuxAlive(slug: string): boolean {
    return Bun.spawnSync(["tmux", "has-session", "-t", tmuxTarget(slug)]).exitCode === 0;
  }

  private killTmux(slug: string) {
    if (this.tmuxAlive(slug)) Bun.spawnSync(["tmux", "kill-session", "-t", tmuxTarget(slug)]);
  }

  async startServer(slug: string) {
    validateSlug(slug);
    return this.exclusive(slug, () => this.launch(slug));
  }

  private async launch(slug: string) {
    const server = this.parts.servers.get(slug);
    if (this.isRunning(slug)) return { ok: true };

    this.closeStaleSessions(slug);
    await this.parts.dirs.ensureDatapacksDir(server.serverDir);

    const cmdStr = formatJavaLaunchCommand(server.engine, server.serverDir, server.javaArgs);
    Bun.spawnSync(["tmux", "new-session", "-d", "-s", tmuxSession(slug), "-c", server.serverDir, cmdStr]);

    this.startPlayerTracking(slug, server.serverDir);
    this.parts.idle.markEmpty(slug);

    return { ok: true };
  }

  closeStaleSessions(slug: string) {
    const { serverId, serverDir } = this.parts.servers.get(slug);
    this.parts.players.closeOpenSessions(serverId, { leftAt: lastLogActivity(serverDir) });
  }

  resumeTracking() {
    for (const { slug, serverDir } of this.parts.servers.rows()) {
      try {
        if (this.isRunning(slug)) this.startPlayerTracking(slug, serverDir);
      } catch (error) {
        console.error(
          JSON.stringify({ level: "error", event: "mc_resume_tracking_failed", slug, error: String(error) }),
        );
      }
    }
  }

  stopAllTracking() {
    for (const slug of [...this.trackingProcesses.keys()]) this.stopTracking(slug);
  }

  startPlayerTracking(slug: string, serverDir: string) {
    this.stopTracking(slug);
    const proc = Bun.spawn(["tail", "-F", "-n", "0", latestLogPath(serverDir)], { stdout: "pipe", stderr: "ignore" });
    this.trackingProcesses.set(slug, proc);
    void this.consumeLog(slug, proc);
  }

  private async consumeLog(slug: string, proc: ReturnType<typeof Bun.spawn>) {
    try {
      if (!(proc.stdout instanceof ReadableStream)) return;
      const reader = proc.stdout.getReader();
      const decoder = new TextDecoder();
      let buffer = "";
      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
        const lines = buffer.split("\n");
        buffer = lines.pop() || "";
        for (const line of lines) {
          if (line.trim()) this.parts.players.parseEvent(slug, line);
        }
      }
    } catch (err) {
      console.error(`[Minecraft] Log tracking for "${slug}" stopped:`, err);
    }
  }

  private stopTracking(slug: string) {
    try {
      this.trackingProcesses.get(slug)?.kill();
    } catch {}
    this.trackingProcesses.delete(slug);
  }

  async stopServer(slug: string) {
    validateSlug(slug);
    return this.exclusive(slug, () => this.halt(slug));
  }

  private async halt(slug: string) {
    const { serverId, serverDir } = this.parts.servers.get(slug);
    this.parts.idle.clearEmpty(slug);
    this.stopTracking(slug);
    this.parts.players.closeOpenSessions(serverId);

    if (this.tmuxAlive(slug)) await this.sendCommand(slug, "stop");
    else this.signal(serverDir, "SIGTERM");
    if (await this.waitUntilStopped(slug, GRACEFUL_STOP_MS)) return { ok: true };

    this.signal(serverDir, "SIGTERM");
    if (await this.waitUntilStopped(slug, KILL_GRACE_MS)) return { ok: true };

    this.signal(serverDir, "SIGKILL");
    this.killTmux(slug);
    return { ok: true };
  }

  private signal(serverDir: string, signal: NodeJS.Signals) {
    this.parts.processes.kill(this.parts.processes.findPids(serverDir), signal);
  }

  private async waitUntilStopped(slug: string, timeoutMs: number): Promise<boolean> {
    const deadline = Date.now() + timeoutMs;
    while (this.isRunning(slug)) {
      if (Date.now() >= deadline) return false;
      await sleep(STOP_POLL_MS);
    }
    return true;
  }

  async restartServer(slug: string) {
    validateSlug(slug);
    return this.exclusive(slug, async () => {
      await this.halt(slug);
      await sleep(RESTART_PAUSE_MS);
      return this.launch(slug);
    });
  }

  getStatus(slug: string) {
    this.parts.servers.get(slug);
    const online = this.isRunning(slug);
    return { online, playerCount: online ? this.parts.players.getOnline(slug).length : 0 };
  }

  isRunning(slug: string): boolean {
    validateSlug(slug);
    if (this.tmuxAlive(slug)) return true;
    if (!this.parts.servers.exists(slug)) return false;
    return this.parts.processes.findPids(this.parts.servers.get(slug).serverDir).length > 0;
  }

  runningSlugs(): string[] {
    return this.parts.servers
      .rows()
      .map((s) => s.slug)
      .filter((slug) => this.isRunning(slug));
  }

  async broadcastShutdownWarning(minutesLeft: number) {
    for (const slug of this.runningSlugs()) {
      if (this.parts.players.getOnline(slug).length > 0) await this.sendCommand(slug, shutdownWarning(minutesLeft));
    }
  }

  async stopAll() {
    const running = this.runningSlugs();
    for (const slug of running) await this.sendCommand(slug, SHUTDOWN_NOTICE);
    await Promise.allSettled(running.map((slug) => this.stopServer(slug)));
  }

  async getConsoleLogs(slug: string, lines = 100) {
    const server = this.parts.servers.get(slug);
    return readLogTail(latestLogPath(server.serverDir), lines);
  }

  async runConsoleCommand(slug: string, command: string) {
    this.parts.servers.get(slug);
    if (!sanitizeCommand(command)) throw new ValidationError("minecraft.commandRequired");
    await this.sendCommand(slug, command);
    return { ok: true };
  }

  async sendCommand(slug: string, command: string) {
    validateSlug(slug);
    Bun.spawnSync(["tmux", "send-keys", "-t", tmuxTarget(slug), sanitizeCommand(command), "C-m"]);
  }
}
