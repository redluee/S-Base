"use client";

import { useState, useEffect, useRef, useCallback } from "react";
import { useParams } from "next/navigation";
import { api, ApiError, type McServerDetail, type McServerStatus } from "@/lib/api";
import { useActionError } from "@/lib/use-action-error";
import { PageAlert } from "@/components/ui/inline-alert";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { t } from "@/lib/lang";
import Link from "next/link";
import { Play, Square, RotateCw, Terminal, FileText, Folder, Loader2, Gamepad2, AlertTriangle, ArrowLeft, Copy, Check, Map } from "lucide-react";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import { Input } from "@/components/ui/input";
import { PlayerPanel, type PlayerLists, type PlayerRef } from "./player-panel";

export default function ServerDashboardPage({ hasFullAccess }: { hasFullAccess: boolean }) {
  const params = useParams<{ slug: string }>();
  const slug = params?.slug || "";

  const [server, setServer] = useState<McServerDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [notFound, setNotFound] = useState(false);
  const [status, setStatus] = useState<McServerStatus>({ online: false, playerCount: 0 });
  const [consoleLines, setConsoleLines] = useState<string[]>([]);
  const [cmd, setCmd] = useState("");
  const [players, setPlayers] = useState<PlayerLists>({ online: [], history: [], banned: [] });
  const [errorLines, setErrorLines] = useState<string[]>([]);
  const [loadingAction, setLoadingAction] = useState("");
  const [copiedPath, setCopiedPath] = useState(false);
  const actionError = useActionError();
  const reportActionError = actionError.report;
  const { error: pollError, report: reportPollError, clear: clearPollError } = useActionError();
  const { confirm, dialog } = useConfirm();

  const consoleRef = useRef<HTMLDivElement>(null);
  const isNearBottomRef = useRef(true);

  const handleCopyPath = async () => {
    if (!server?.serverDir) return;
    try {
      if (navigator?.clipboard?.writeText) {
        await navigator.clipboard.writeText(server.serverDir);
      } else {
        const textarea = document.createElement("textarea");
        textarea.value = server.serverDir;
        textarea.style.position = "fixed";
        textarea.style.opacity = "0";
        document.body.appendChild(textarea);
        textarea.select();
        document.execCommand("copy");
        document.body.removeChild(textarea);
      }
      setCopiedPath(true);
      setTimeout(() => {
        setCopiedPath(false);
      }, 2000);
    } catch (err) {
      actionError.report(err, "minecraft.copyFailed");
    }
  };

  const refreshStatus = useCallback(async () => {
    if (!slug || notFound) return;
    try {
      const st = await api.minecraft.servers.status(slug);
      setStatus(st);
      const p = await api.minecraft.servers.players.list(slug);
      setPlayers({
        online: p.online || [],
        history: p.history || [],
        banned: p.banned || [],
      });
      if (st.online) {
        setErrorLines([]);
      } else {
        const err = await api.minecraft.servers.error(slug);
        if (err && Array.isArray(err.lines) && err.lines.length > 0) {
          setErrorLines(err.lines);
        } else {
          setErrorLines([]);
        }
      }
      const c = await api.minecraft.servers.console.get(slug, 100);
      if (c && Array.isArray(c.lines)) {
        setConsoleLines(c.lines);
      }
      clearPollError();
    } catch (err) {
      reportPollError(err, "minecraft.statusFailed");
    }
  }, [slug, notFound, clearPollError, reportPollError]);

  useEffect(() => {
    if (!slug) return;

    api.minecraft.servers.get(slug)
      .then((data) => {
        if (!data) {
          setNotFound(true);
        } else {
          setServer(data);
          setNotFound(false);
          refreshStatus();
        }
      })
      .catch((err) => {
        if (err instanceof ApiError && err.status === 404) setNotFound(true);
        else reportActionError(err, "minecraft.loadFailed");
      })
      .finally(() => {
        setLoading(false);
      });

    const interval = setInterval(refreshStatus, 5000);
    return () => {
      clearInterval(interval);
    };
  }, [slug, refreshStatus, reportActionError]);

  useEffect(() => {
    if (consoleRef.current && isNearBottomRef.current) {
      consoleRef.current.scrollTop = consoleRef.current.scrollHeight;
    }
  }, [consoleLines]);

  const handleConsoleScroll = () => {
    const el = consoleRef.current;
    if (!el) return;
    const distanceFromBottom = el.scrollHeight - el.scrollTop - el.clientHeight;
    isNearBottomRef.current = distanceFromBottom < 40;
  };

  const handleAction = async (action: "start" | "stop" | "restart") => {
    if (!slug) return;
    setLoadingAction(action);
    actionError.clear();
    try {
      await api.minecraft.servers[action](slug);
      await refreshStatus();
    } catch (e: unknown) {
      actionError.report(e, "minecraft.actionFailed");
    } finally {
      setLoadingAction("");
    }
  };

  const handleCommand = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!cmd.trim() || !slug) return;
    try {
      await api.minecraft.servers.console.send(slug, cmd);
      setCmd("");
    } catch (e: unknown) {
      actionError.report(e, "minecraft.actionFailed");
    }
  };

  const playerAction = async (action: () => Promise<unknown>) => {
    actionError.clear();
    try {
      await action();
      await refreshStatus();
    } catch (e: unknown) {
      actionError.report(e, "minecraft.actionFailed");
    }
  };

  const handleOp = async ({ uuid, name }: PlayerRef) => {
    const confirmed = await confirm(t("minecraft.players.opConfirm", { name }), {
      description: t("minecraft.players.opHint"),
      confirmLabel: t("minecraft.players.opAction"),
    });
    if (confirmed) await playerAction(() => api.minecraft.servers.players.op(slug, uuid));
  };

  const handleKick = async ({ uuid, name }: PlayerRef) => {
    const confirmed = await confirm(t("minecraft.players.kickConfirm", { name }), {
      description: t("minecraft.players.kickHint"),
      confirmLabel: t("Kick"),
    });
    if (confirmed) await playerAction(() => api.minecraft.servers.players.kick(slug, uuid));
  };

  const handleBan = async ({ uuid, name }: PlayerRef) => {
    const reason = prompt(`${t("Ban this player?")} (${name})`);
    if (reason !== null) await playerAction(() => api.minecraft.servers.players.ban(slug, uuid, reason));
  };

  const handleUnban = async ({ uuid, name }: PlayerRef) => {
    const confirmed = await confirm(t("Unban this player?"), { description: name, confirmLabel: t("Unban") });
    if (confirmed) await playerAction(() => api.minecraft.servers.players.unban(slug, uuid));
  };

  if (loading) {
    return (
      <div className="p-12 text-center text-zinc-500 flex items-center justify-center gap-2">
        <Loader2 className="size-5 animate-spin text-zinc-400" />
        <span>{t("Loading...")}</span>
      </div>
    );
  }

  if (notFound || !server) {
    return (
      <div className="p-6 max-w-2xl mx-auto mt-12 space-y-6">
        <div className="p-8 rounded-2xl bg-zinc-900 border border-white/10 text-center space-y-4">
          <div className="size-12 rounded-xl bg-amber-500/10 border border-amber-500/20 flex items-center justify-center text-amber-400 mx-auto">
            <AlertTriangle className="size-6" />
          </div>
          <div>
            <h1 className="font-display text-xl font-bold text-zinc-100">{t("Server not found")}</h1>
            <p className="text-sm text-zinc-400 mt-1">
              {t("The requested server does not exist or has been removed.")}
            </p>
          </div>
          <div className="pt-2">
            <ButtonLink href="/games/minecraft" variant="outline" className="gap-2">
              <ArrowLeft className="size-4" />
              {t("Back to server overview")}
            </ButtonLink>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="p-6 max-w-7xl mx-auto space-y-6">
      {dialog}
      <PageAlert>{actionError.error ?? pollError}</PageAlert>
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 p-5 rounded-2xl bg-zinc-900 border border-white/10">
        <div className="flex items-center gap-4">
          <div className="size-12 rounded-xl bg-sky-500/15 border border-sky-500/30 flex items-center justify-center text-sky-400 shadow-[0_0_1.5rem_-0.25rem_rgba(14,165,233,0.4)]">
            <Gamepad2 className="size-6" />
          </div>
          <div>
            <h1 className="font-display text-2xl font-black text-zinc-100">{server.displayName}</h1>
            <div className="flex items-center gap-3 text-xs text-zinc-400 mt-1 flex-wrap">
              <span>{server.slug}</span>
              <span>•</span>
              <span className="uppercase text-brand font-bold">v{server.mcVersion}</span>
              <span>•</span>
              <span className="uppercase">{server.engine}</span>
              {server.serverDir && (
                <>
                  <span>•</span>
                  <span className="font-mono text-zinc-500 truncate max-w-[200px] sm:max-w-xs md:max-w-md" title={server.serverDir}>
                    {server.serverDir}
                  </span>
                </>
              )}
            </div>
          </div>
        </div>
        
        <div className="flex items-center gap-3 flex-wrap">
          {server.serverDir && (
            <Button
              size="sm"
              variant="outline"
              onClick={handleCopyPath}
              title={`${t("Copy server path")}: ${server.serverDir}`}
              className="gap-1.5 border-white/10 hover:bg-zinc-800"
            >
              {copiedPath ? (
                <>
                  <Check className="size-4 text-emerald-400" />
                  <span className="text-emerald-400 font-medium">{t("Copied!")}</span>
                </>
              ) : (
                <>
                  <Copy className="size-4" />
                  <span>{t("Copy server path")}</span>
                </>
              )}
            </Button>
          )}

          <div className={`px-3 py-1.5 rounded-lg text-sm font-bold flex items-center gap-2 ${status.online ? "bg-emerald-500/10 text-emerald-400 border border-emerald-500/20" : "bg-zinc-800 text-zinc-400 border border-white/10"}`}>
            <div className={`size-2 rounded-full ${status.online ? "bg-emerald-400 animate-pulse" : "bg-zinc-500"}`} />
            {status.online ? t("Online") : t("Offline")}
          </div>
          
          {status.online ? (
            <>
              {hasFullAccess && (
                <>
                  <Button size="sm" variant="destructive" onClick={() => handleAction("stop")} disabled={!!loadingAction}>
                    {loadingAction === "stop" ? <Loader2 className="size-4 animate-spin" /> : <Square className="size-4 mr-1.5 fill-current" />}
                    {t("Stop")}
                  </Button>
                  <Button size="sm" variant="outline" onClick={() => handleAction("restart")} disabled={!!loadingAction}>
                    {loadingAction === "restart" ? <Loader2 className="size-4 animate-spin" /> : <RotateCw className="size-4 mr-1.5" />}
                    {t("Restart")}
                  </Button>
                </>
              )}
            </>
          ) : (
            <Button size="sm" className="bg-brand hover:bg-brand-hover text-on-brand" onClick={() => handleAction("start")} disabled={!!loadingAction}>
              {loadingAction === "start" ? <Loader2 className="size-4 animate-spin" /> : <Play className="size-4 mr-1.5 fill-current" />}
              {t("Start")}
            </Button>
          )}
        </div>
      </div>
      <div className="flex items-center gap-2 overflow-x-auto pb-2">
        <Link href={`/games/minecraft/${slug}`} className="max-sm:inline-flex max-sm:min-h-11 max-sm:items-center px-4 py-2 rounded-lg bg-zinc-800 text-zinc-100 text-sm font-semibold whitespace-nowrap">
          {t("Server Dashboard")}
        </Link>
        {hasFullAccess && (
          <>
            <Link href={`/games/minecraft/${slug}/properties`} className="max-sm:min-h-11 px-4 py-2 rounded-lg bg-zinc-900 hover:bg-zinc-800 text-zinc-400 hover:text-zinc-100 transition-colors text-sm font-semibold flex items-center gap-2 whitespace-nowrap border border-white/5">
              <FileText className="size-4" /> {t("Properties")}
            </Link>
            <Link href={`/games/minecraft/${slug}/files`} className="max-sm:min-h-11 px-4 py-2 rounded-lg bg-zinc-900 hover:bg-zinc-800 text-zinc-400 hover:text-zinc-100 transition-colors text-sm font-semibold flex items-center gap-2 whitespace-nowrap border border-white/5">
              <Folder className="size-4" /> {t("File Manager")}
            </Link>
          </>
        )}
        {server.hasMap && (
          <Link href={`/games/minecraft/${slug}/map`} className="max-sm:min-h-11 px-4 py-2 rounded-lg bg-zinc-900 hover:bg-zinc-800 text-zinc-400 hover:text-zinc-100 transition-colors text-sm font-semibold flex items-center gap-2 whitespace-nowrap border border-white/5">
            <Map className="size-4 text-brand" /> {t("World Map")}
          </Link>
        )}
      </div>
      {!status.online && errorLines.length > 0 && (
        <div className="p-4 rounded-xl bg-red-500/10 border border-red-500/20">
          <div className="flex items-center gap-2 text-red-400 font-bold mb-2">
            <AlertTriangle className="size-5" />
            {t("Server failed to start")}
          </div>
          <pre className="text-xs font-mono text-red-300 bg-red-950/50 p-3 rounded-lg overflow-x-auto max-h-40">
            {errorLines.join("\n")}
          </pre>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div data-theme="dark" className="lg:col-span-2 flex flex-col h-[500px] rounded-2xl bg-[#0c0c0c] border border-white/10 overflow-hidden shadow-xl">
          <div className="p-3 bg-zinc-900 border-b border-white/10 flex items-center gap-2 text-zinc-400 font-semibold text-sm">
            <Terminal className="size-4" />
            {t("Console")}
          </div>
          <div ref={consoleRef} onScroll={handleConsoleScroll} tabIndex={0} role="log" aria-label={t("Console")} className="flex-1 overflow-y-auto p-4 font-mono text-[11px] leading-snug text-zinc-300">
            {consoleLines.map((line, i) => (
              <div key={i} className="whitespace-pre-wrap break-words">{line}</div>
            ))}
          </div>
          <form onSubmit={handleCommand} className="p-2 bg-zinc-900 border-t border-white/10">
            <Input
              value={cmd}
              onChange={(e) => setCmd(e.target.value)}
              placeholder={t("Type a command...")}
              aria-label={t("Type a command...")}
              className="bg-black/50 border-white/10 font-mono text-sm focus-visible:ring-sky-500"
              disabled={!status.online || !hasFullAccess}
              autoCapitalize="off"
              autoCorrect="off"
              spellCheck={false}
            />
          </form>
        </div>
        <PlayerPanel
          players={players}
          playerCount={status.playerCount}
          hasFullAccess={hasFullAccess}
          onOp={handleOp}
          onKick={handleKick}
          onBan={handleBan}
          onUnban={handleUnban}
        />
      </div>
    </div>
  );
}
