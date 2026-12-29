import { Ban, Shield, ShieldCheck, UserMinus, Users, type LucideIcon } from "lucide-react";
import type { McBannedPlayer, McPlayerStat } from "@/lib/api";
import { t } from "@/lib/lang";
import { Button } from "@/components/ui/button";
import { formatPlaytime } from "./playtime";

const HISTORY_LIMIT = 15;

export interface PlayerRef {
  uuid: string;
  name: string;
}

export interface PlayerLists {
  online: McPlayerStat[];
  history: McPlayerStat[];
  banned: McBannedPlayer[];
}

interface PlayerPanelProps {
  players: PlayerLists;
  playerCount: number;
  hasFullAccess: boolean;
  onOp: (player: PlayerRef) => void;
  onKick: (player: PlayerRef) => void;
  onBan: (player: PlayerRef) => void;
  onUnban: (player: PlayerRef) => void;
}

const refOf = (p: McPlayerStat): PlayerRef => ({ uuid: p.playerUuid, name: p.playerName || p.playerUuid });
const bannedRef = (b: McBannedPlayer): PlayerRef => ({ uuid: b.uuid || b.name, name: b.name || b.uuid });

function PlayerAvatar({ name, muted = false }: { name: string; muted?: boolean }) {
  return (
    /* eslint-disable-next-line @next/next/no-img-element */
    <img
      src={`https://mc-heads.net/avatar/${name}/32`}
      alt=""
      className={`size-8 rounded bg-zinc-800 shrink-0 ${muted ? "grayscale" : ""}`}
      onError={(e) => {
        const fallback = `https://minotar.net/avatar/${name}/32`;
        if (e.currentTarget.src !== fallback) e.currentTarget.src = fallback;
      }}
    />
  );
}

function PlayerAction({ icon: Icon, label, player, className, onAction }: {
  icon: LucideIcon;
  label: string;
  player: PlayerRef;
  className: string;
  onAction: (player: PlayerRef) => void;
}) {
  return (
    <Button
      size="icon"
      variant="ghost"
      className={`size-11 sm:size-8 ${className}`}
      title={label}
      aria-label={`${label}: ${player.name}`}
      onClick={() => onAction(player)}
    >
      <Icon className="size-4" />
    </Button>
  );
}

export function PlayerPanel({ players, playerCount, hasFullAccess, onOp, onKick, onBan, onUnban }: PlayerPanelProps) {
  const isOnline = (p: McPlayerStat) => players.online.some((o) => o.playerUuid === p.playerUuid);
  const isBanned = (p: McPlayerStat) =>
    players.banned.some((b) => b.uuid === p.playerUuid || (p.playerName && b.name?.toLowerCase() === p.playerName.toLowerCase()));
  const history = players.history.filter((p) => !isOnline(p) && !isBanned(p)).slice(0, HISTORY_LIMIT);

  return (
    <div className="flex flex-col h-[500px] rounded-2xl bg-zinc-900 border border-white/10 overflow-hidden">
      <div className="p-3 bg-zinc-900 border-b border-white/10 flex items-center justify-between text-zinc-400 font-semibold text-sm">
        <h2 className="flex items-center gap-2">
          <Users className="size-4" />
          {t("Players")}
        </h2>
        <span className="text-xs bg-zinc-800 px-2 py-0.5 rounded text-zinc-300">{playerCount} {t("Online").toLowerCase()}</span>
      </div>

      <div className="flex-1 overflow-y-auto p-2 space-y-1">
        {players.online.length === 0 && (
          <div className="p-4 text-center text-zinc-400 text-sm">{t("No players online.")}</div>
        )}
        {players.online.map((p) => (
          <div key={p.playerUuid} className="flex items-center justify-between gap-2 p-2 rounded-lg hover:bg-zinc-800 transition-colors">
            <div className="flex items-center gap-2 min-w-0">
              <PlayerAvatar name={refOf(p).name} />
              <div className="min-w-0">
                <div className="text-sm font-bold text-zinc-200 truncate">{refOf(p).name}</div>
                <div className="text-xs text-zinc-400">{formatPlaytime(p.totalPlaytime)} {t("Total playtime")}</div>
              </div>
            </div>
            {hasFullAccess && (
              <div className="flex items-center shrink-0">
                <PlayerAction icon={Shield} label={t("minecraft.players.opAction")} player={refOf(p)} className="text-sky-400 hover:bg-sky-500/20" onAction={onOp} />
                <PlayerAction icon={UserMinus} label={t("Kick")} player={refOf(p)} className="text-amber-400 hover:bg-amber-500/20" onAction={onKick} />
                <PlayerAction icon={Ban} label={t("Ban")} player={refOf(p)} className="text-red-400 hover:bg-red-500/20" onAction={onBan} />
              </div>
            )}
          </div>
        ))}

        {history.length > 0 && (
          <h3 className="px-2 pt-4 pb-2 text-xs font-bold text-zinc-400">{t("History")}</h3>
        )}
        {history.map((p) => (
          <div key={p.playerUuid} className="flex items-center justify-between gap-2 p-2 rounded-lg hover:bg-zinc-800/60 transition-colors">
            <div className="flex items-center gap-2 min-w-0">
              <PlayerAvatar name={refOf(p).name} muted />
              <div className="min-w-0">
                <div className="text-sm font-semibold text-zinc-300 truncate">{refOf(p).name}</div>
                <div className="text-xs text-zinc-400">
                  {formatPlaytime(p.totalPlaytime)} • {t("Last seen")} {p.lastSeen ? new Date(p.lastSeen).toLocaleString("nl-NL", { dateStyle: "short", timeStyle: "short" }) : "-"}
                </div>
              </div>
            </div>
            {hasFullAccess && (
              <PlayerAction icon={Ban} label={t("Ban")} player={refOf(p)} className="text-red-400 hover:bg-red-500/20" onAction={onBan} />
            )}
          </div>
        ))}

        {players.banned.length > 0 && (
          <h3 className="px-2 pt-4 pb-2 text-xs font-bold text-red-400 flex items-center gap-1.5">
            <Ban className="size-3" />
            {t("Banned Players")} ({players.banned.length})
          </h3>
        )}
        {players.banned.map((b) => (
          <div key={bannedRef(b).uuid} className="flex items-center justify-between gap-2 p-2 rounded-lg bg-red-950/20 border border-red-500/20">
            <div className="flex items-center gap-2 min-w-0">
              <PlayerAvatar name={bannedRef(b).name} muted />
              <div className="min-w-0">
                <div className="text-sm font-semibold text-red-200 truncate">{bannedRef(b).name}</div>
                <div className="text-xs text-red-300/90 truncate">{b.reason || t("Banned")}</div>
              </div>
            </div>
            {hasFullAccess && (
              <Button
                size="sm"
                variant="ghost"
                className="h-11 sm:h-8 text-xs text-emerald-400 hover:bg-emerald-500/20"
                aria-label={`${t("Unban")}: ${bannedRef(b).name}`}
                onClick={() => onUnban(bannedRef(b))}
              >
                <ShieldCheck className="size-3.5" />
                {t("Unban")}
              </Button>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}
