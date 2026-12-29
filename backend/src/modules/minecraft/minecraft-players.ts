import { and, desc, eq, gte, isNull } from "drizzle-orm";
import { existsSync } from "fs";
import { readFile, writeFile } from "fs/promises";
import db from "../../db/client";
import { mc_player_sessions, mc_player_stats } from "../../db/schema/minecraft";
import type { MinecraftService } from "./index";
import { parsePlayerEvent, playerInDisplayName } from "./player-events";
import { bannedPlayersPath } from "./server-layout";
import type { PingResult } from "./server-ping";

const PING_LAG_MS = 30_000;

type PlayerStat = typeof mc_player_stats.$inferSelect;

export interface BannedPlayer {
  uuid: string;
  name: string;
  created?: string;
  expires?: string;
  reason?: string;
  source?: string;
}

async function readBanList(path: string): Promise<BannedPlayer[]> {
  if (!existsSync(path)) return [];
  try {
    const parsed: unknown = JSON.parse(await readFile(path, "utf-8"));
    return Array.isArray(parsed) ? (parsed as BannedPlayer[]) : [];
  } catch {
    return [];
  }
}

export class MinecraftPlayers {
  private readonly loginIds = new Map<string, string>();
  private readonly loggingIn = new Map<number, Set<string>>();

  constructor(private readonly parts: Pick<MinecraftService, "idle" | "lifecycle" | "servers">) {}

  private statByUuid(serverId: number, uuid: string) {
    return db
      .select()
      .from(mc_player_stats)
      .where(and(eq(mc_player_stats.serverId, serverId), eq(mc_player_stats.playerUuid, uuid)))
      .get();
  }

  private uuidByName(serverId: number, name: string): string | undefined {
    const stat = db
      .select({ uuid: mc_player_stats.playerUuid })
      .from(mc_player_stats)
      .where(and(eq(mc_player_stats.serverId, serverId), eq(mc_player_stats.playerName, name)))
      .orderBy(desc(mc_player_stats.statId))
      .get();
    return this.loginIds.get(`${serverId}:${name}`) ?? stat?.uuid;
  }

  parseEvent(slug: string, line: string) {
    const event = parsePlayerEvent(line);
    if (!event) return;
    const { serverId } = this.parts.servers.get(slug);

    if (event.type === "identified") {
      this.identify(serverId, event.name, event.uuid);
      return;
    }
    const uuid = this.uuidOfEvent(slug, serverId, event);
    if (!uuid) return;
    this.closeOpenSessions(serverId, { playerUuid: uuid });
    if (event.type === "joined") {
      this.openSession(serverId, uuid);
      this.parts.idle.clearEmpty(slug);
    } else if (this.getOnline(slug).length === 0) {
      this.parts.idle.markEmpty(slug);
    }
  }

  private uuidOfEvent(
    slug: string,
    serverId: number,
    { type, displayName }: { type: "joined" | "left"; displayName: string },
  ): string | undefined {
    const loggingIn = this.loggingIn.get(serverId);
    const candidates =
      type === "joined" ? [...(loggingIn ?? [])] : this.getOnline(slug).map((player) => player.playerName);
    const name = playerInDisplayName(displayName, candidates);
    if (type === "joined" && name) loggingIn?.delete(name);
    return this.uuidByName(serverId, name ?? displayName);
  }

  private identify(serverId: number, name: string, uuid: string) {
    this.loginIds.set(`${serverId}:${name}`, uuid);
    this.loggingIn.set(serverId, (this.loggingIn.get(serverId) ?? new Set()).add(name));
    const stat = this.statByUuid(serverId, uuid);
    if (!stat) {
      db.insert(mc_player_stats).values({ serverId, playerUuid: uuid, playerName: name }).run();
    } else if (stat.playerName !== name) {
      db.update(mc_player_stats).set({ playerName: name }).where(eq(mc_player_stats.statId, stat.statId)).run();
    }
  }

  private openSession(serverId: number, playerUuid: string) {
    db.insert(mc_player_sessions).values({ serverId, playerUuid, joinedAt: new Date().toISOString() }).run();
  }

  private openSessions(serverId: number, playerUuid?: string) {
    const filters = [eq(mc_player_sessions.serverId, serverId), isNull(mc_player_sessions.leftAt)];
    if (playerUuid) filters.push(eq(mc_player_sessions.playerUuid, playerUuid));
    return db
      .select()
      .from(mc_player_sessions)
      .where(and(...filters))
      .all();
  }

  closeOpenSessions(
    serverId: number,
    { playerUuid, leftAt = new Date() }: { playerUuid?: string; leftAt?: Date } = {},
  ) {
    for (const session of this.openSessions(serverId, playerUuid)) this.closeSession(session, leftAt);
  }

  private closeSession(session: typeof mc_player_sessions.$inferSelect, leftAt: Date) {
    const end = new Date(Math.max(leftAt.getTime(), Date.parse(session.joinedAt)));
    db.update(mc_player_sessions)
      .set({ leftAt: end.toISOString() })
      .where(eq(mc_player_sessions.sessionId, session.sessionId))
      .run();
    const stat = this.statByUuid(session.serverId, session.playerUuid);
    if (!stat) return;
    const seconds = Math.floor((end.getTime() - Date.parse(session.joinedAt)) / 1000);
    db.update(mc_player_stats)
      .set({ lastSeen: end.toISOString(), totalPlaytime: (stat.totalPlaytime || 0) + seconds })
      .where(eq(mc_player_stats.statId, stat.statId))
      .run();
  }

  reconcile(serverId: number, ping: Pick<PingResult, "onlineCount" | "players">) {
    if (ping.players.length !== ping.onlineCount) return;
    const present = new Set<string>();
    for (const name of ping.players) {
      const uuid = this.uuidByName(serverId, name);
      if (!uuid) return;
      present.add(uuid);
    }

    const settledBefore = Date.now() - PING_LAG_MS;
    const open = this.openSessions(serverId);
    for (const session of open) {
      if (!present.has(session.playerUuid) && Date.parse(session.joinedAt) < settledBefore) {
        this.closeSession(session, new Date());
      }
    }
    const tracked = new Set(open.map((session) => session.playerUuid));
    for (const uuid of present) {
      if (!tracked.has(uuid) && !this.leftSince(serverId, uuid, settledBefore)) this.openSession(serverId, uuid);
    }
  }

  private leftSince(serverId: number, playerUuid: string, since: number): boolean {
    return !!db
      .select({ sessionId: mc_player_sessions.sessionId })
      .from(mc_player_sessions)
      .where(
        and(
          eq(mc_player_sessions.serverId, serverId),
          eq(mc_player_sessions.playerUuid, playerUuid),
          gte(mc_player_sessions.leftAt, new Date(since).toISOString()),
        ),
      )
      .get();
  }

  async list(slug: string) {
    const server = this.parts.servers.get(slug);
    const online = this.getOnline(slug);
    const history = db.select().from(mc_player_stats).where(eq(mc_player_stats.serverId, server.serverId)).all();
    const banned = await readBanList(bannedPlayersPath(server.serverDir));
    return { online, history, banned };
  }

  getOnline(slug: string): PlayerStat[] {
    const server = this.parts.servers.get(slug);

    const activeSessions = db
      .select()
      .from(mc_player_sessions)
      .where(and(eq(mc_player_sessions.serverId, server.serverId), isNull(mc_player_sessions.leftAt)))
      .all();
    const activeUuids = Array.from(new Set(activeSessions.map((s) => s.playerUuid)));
    if (activeUuids.length === 0) return [];

    const statsMap = new Map(
      db
        .select()
        .from(mc_player_stats)
        .where(eq(mc_player_stats.serverId, server.serverId))
        .all()
        .map((s) => [s.playerUuid, s]),
    );

    const now = Date.now();
    return activeUuids.map((uuid) => {
      const baseStat = statsMap.get(uuid);
      const session = activeSessions
        .filter((s) => s.playerUuid === uuid)
        .sort((a, b) => new Date(b.joinedAt).getTime() - new Date(a.joinedAt).getTime())[0];
      const live = session ? Math.max(0, Math.floor((now - new Date(session.joinedAt).getTime()) / 1000)) : 0;
      if (baseStat) return { ...baseStat, totalPlaytime: (baseStat.totalPlaytime || 0) + live };
      return {
        statId: 0,
        serverId: server.serverId,
        playerUuid: uuid,
        playerName: uuid,
        firstSeen: new Date().toISOString(),
        lastSeen: null,
        totalPlaytime: live,
      };
    });
  }

  private resolveName(slug: string, uuid: string) {
    const server = this.parts.servers.get(slug);
    return this.statByUuid(server.serverId, uuid)?.playerName || uuid;
  }

  async op(slug: string, uuid: string) {
    await this.parts.lifecycle.sendCommand(slug, `op ${this.resolveName(slug, uuid)}`);
    return { ok: true };
  }

  async deop(slug: string, uuid: string) {
    await this.parts.lifecycle.sendCommand(slug, `deop ${this.resolveName(slug, uuid)}`);
    return { ok: true };
  }

  async kick(slug: string, uuid: string, reason?: string) {
    await this.parts.lifecycle.sendCommand(slug, `kick ${this.resolveName(slug, uuid)} ${reason || ""}`);
    return { ok: true };
  }

  async ban(slug: string, uuid: string, reason?: string) {
    const server = this.parts.servers.get(slug);
    const playerName = this.resolveName(slug, uuid);

    if (this.parts.lifecycle.isRunning(slug)) {
      await this.parts.lifecycle.sendCommand(slug, `ban ${playerName} ${reason || ""}`);
    }

    const bannedPath = bannedPlayersPath(server.serverDir);
    const list = await readBanList(bannedPath);
    const alreadyBanned = list.some(
      (item) => item.name?.toLowerCase() === playerName.toLowerCase() || item.uuid === uuid,
    );
    if (!alreadyBanned) {
      list.push({
        uuid,
        name: playerName,
        created: new Date().toISOString(),
        expires: "forever",
        reason: reason || "Banned by an operator.",
        source: "Server",
      });
      await writeFile(bannedPath, JSON.stringify(list, null, 2));
    }
    return { ok: true };
  }

  async unban(slug: string, uuid: string) {
    const server = this.parts.servers.get(slug);
    const playerName = this.resolveName(slug, uuid);

    if (this.parts.lifecycle.isRunning(slug)) {
      await this.parts.lifecycle.sendCommand(slug, `pardon ${playerName}`);
    }

    const bannedPath = bannedPlayersPath(server.serverDir);
    if (existsSync(bannedPath)) {
      const updated = (await readBanList(bannedPath)).filter(
        (item) => item.uuid !== uuid && item.name?.toLowerCase() !== playerName.toLowerCase(),
      );
      await writeFile(bannedPath, JSON.stringify(updated, null, 2));
    }
    return { ok: true };
  }
}
