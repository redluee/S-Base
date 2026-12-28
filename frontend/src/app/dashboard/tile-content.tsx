import { parseDateString, today } from "@backend/shared/dates";
import { todoColorHex } from "@backend/shared/todo";
import type { DashboardGlances, DashboardLists, DashboardMinecraft, DashboardMinor } from "@backend/types/dashboard";
import type { ReactNode } from "react";
import { formatMoney, formatSignedMoney } from "@/app/finance/lib/finance-format";
import { CategoryIcon } from "@/components/motion/category-icon";
import { ModuleIcon } from "@/components/module-icon";
import { t } from "@/lib/lang";
import type { ModuleId } from "@/lib/modules";
import { cn } from "@/lib/utils";
import { plural } from "./signals";
import type { TileSize } from "./tile-layout";
import { Bars, Meter, PagePeek, PosterFan, Ring, Sparkline, WeekDots } from "./tile-visuals";

export interface TileContent {
  value?: ReactNode;
  caption?: ReactNode;
  /** Beside the text on wide tiles, above it on heroes. */
  visual?: ReactNode;
  /** Little accent in the lower right corner of a small tile. */
  mini?: ReactNode;
}

interface TileContext {
  hideAmounts: boolean;
  size: TileSize;
}

/** Money with the cents set smaller, so the figure reads at a glance and still shows every cent. */
function Amount({ cents, hidden }: { cents: number; hidden: boolean }) {
  if (hidden) {
    return (
      <span>
        <span className="sr-only">{t("dashboard.amounts.hidden")}</span>
        <span aria-hidden="true" className="tracking-widest text-muted-foreground">••••••</span>
      </span>
    );
  }
  const [whole, fraction] = formatMoney(cents).split(",");
  return (
    <span className="whitespace-nowrap">
      {whole}
      <span className="text-[0.65em] text-muted-foreground">,{fraction}</span>
    </span>
  );
}

function agoText(days: number | null): string {
  if (days === null) return t("dashboard.ago.never");
  if (days <= 0) return t("dashboard.ago.today");
  return days === 1 ? t("dashboard.ago.yesterday") : t("dashboard.ago.days", { count: String(days) });
}

function ListRows({ lists, limit }: { lists: DashboardLists["lists"]; limit: number }) {
  return (
    <ul className="flex w-full flex-col justify-center gap-2.5">
      {lists.slice(0, limit).map((list) => (
        <li key={list.id} className="flex items-center gap-2.5 text-sm">
          <CategoryIcon icon={list.icon} color={todoColorHex(list.color)} className="size-4" />
          <span className="min-w-0 flex-1 truncate">{list.name}</span>
          <span className="text-xs text-muted-foreground tabular-nums">{list.count}</span>
        </li>
      ))}
    </ul>
  );
}

function StatusDot({ online }: { online: boolean }) {
  return (
    <span className="relative flex size-2 shrink-0" aria-hidden="true">
      {online && <span className="absolute inset-0 animate-ping rounded-full bg-(--module-color)/60" />}
      <span className={cn("relative size-2 rounded-full", online ? "bg-(--module-color)" : "bg-white/25")} />
    </span>
  );
}

function minecraftContent({ servers }: DashboardMinecraft, { size }: TileContext): TileContent {
  if (servers.length === 0) return { value: t("dashboard.minecraft.none") };
  const online = servers.filter((server) => server.online);
  const players = online.reduce((sum, server) => sum + server.players, 0);
  const status =
    online.length > 1
      ? t("dashboard.minecraft.onlineMany", { count: String(online.length) })
      : t(online.length === 1 ? "dashboard.minecraft.online" : "dashboard.minecraft.offline");
  return {
    value: (
      <span className="flex items-center gap-2.5">
        <StatusDot online={online.length > 0} />
        {status}
      </span>
    ),
    caption: online.length > 0 ? plural("dashboard.minecraft.players", players) : plural("dashboard.minecraft.servers", servers.length),
    visual: (
      <ul className="flex w-full flex-col justify-center gap-2.5">
        {servers.slice(0, size === "wide" ? 3 : 6).map((server) => (
          <li key={server.slug} className="flex items-center gap-2.5 text-sm">
            <StatusDot online={server.online} />
            <span className={cn("min-w-0 flex-1 truncate", !server.online && "text-muted-foreground")}>{server.name}</span>
            {server.online && (
              <span className="text-xs text-muted-foreground">{plural("dashboard.minecraft.players", server.players)}</span>
            )}
          </li>
        ))}
      </ul>
    ),
  };
}

function minorContent({ sprint, progress, daysUntilShowAndGrow: days }: DashboardMinor): TileContent {
  if (!sprint) return { value: t("dashboard.minor.none"), caption: t("dashboard.minor.noneHint") };
  const upcoming = days !== null && days >= 0;
  const label = t("dashboard.minor.progress", { percent: String(Math.round(progress * 100)) });
  return {
    value: !upcoming ? t("dashboard.minor.done") : days === 0 ? t("dashboard.minor.today") : plural("dashboard.minor.days", days),
    caption: upcoming ? t("dashboard.minor.until") : sprint.name,
    visual: (
      <div className="flex size-full items-center justify-end gap-4">
        <span className="line-clamp-2 min-w-0 text-right text-sm text-pretty text-muted-foreground">{sprint.name}</span>
        <Ring share={progress} label={label} className="size-20 shrink-0" />
      </div>
    ),
    mini: <Ring share={progress} label={label} className="size-11" />,
  };
}

/** What a tile says for its module, or null when there is nothing beyond its title. */
export function tileContent(id: ModuleId, glances: DashboardGlances, context: TileContext): TileContent | null {
  const { size, hideAmounts } = context;
  switch (id) {
    case "finance": {
      const data = glances.finance;
      if (!data) return null;
      if (data.totalCents === null) return { value: t("dashboard.finance.empty"), caption: t("dashboard.finance.emptyHint") };
      return {
        value: <Amount cents={data.totalCents} hidden={hideAmounts} />,
        caption:
          data.changeCents === null || hideAmounts
            ? t("dashboard.finance.total")
            : t("dashboard.finance.change", { amount: formatSignedMoney(data.changeCents) }),
        visual: <Sparkline points={data.history} label={t("dashboard.finance.chart")} />,
      };
    }
    case "workout": {
      const data = glances.workout;
      if (!data) return null;
      const counts = data.week.map((day) => day.count);
      const total = counts.reduce((sum, count) => sum + count, 0);
      const trainedDays = counts.filter((count) => count > 0).length;
      const todayIndex = data.week.findIndex((day) => day.date === today());
      const label = t("dashboard.workout.weekLabel", { count: String(trainedDays) });
      const dots = <WeekDots counts={counts} todayIndex={todayIndex} label={label} />;
      return {
        value: (
          <>
            {plural("dashboard.workout.week", total)}
            <span className="sr-only"> {t("dashboard.workout.thisWeek")}</span>
          </>
        ),
        caption: size === "small" ? t("dashboard.workout.thisWeek") : agoText(data.daysAgo),
        visual:
          size === "wide" ? (
            dots
          ) : (
            <div className="flex size-full flex-col gap-6">
              <div className="min-h-0 flex-1">
                <Bars values={data.weekCounts} label={t("dashboard.workout.weeksLabel")} />
              </div>
              {dots}
            </div>
          ),
      };
    }
    case "lists": {
      const data = glances.lists;
      if (!data) return null;
      if (data.total === 0) return { value: t("dashboard.lists.empty"), caption: t("dashboard.lists.emptyHint") };
      return {
        value: plural("dashboard.lists.total", data.total),
        caption: size === "small" ? data.lists[0].name : undefined,
        visual: <ListRows lists={data.lists} limit={size === "wide" ? 4 : 5} />,
      };
    }
    case "movies": {
      const data = glances.movies;
      if (!data) return null;
      const year = t("dashboard.movies.year", { count: String(data.watchedThisYear) });
      if (data.watchlist === 0) return { value: t("dashboard.movies.empty"), caption: year };
      return {
        value: plural("dashboard.movies.watchlist", data.watchlist),
        caption: t("dashboard.movies.onWatchlist"),
        visual: <PosterFan posters={data.posters} limit={size === "wide" ? 4 : 5} className={size === "wide" ? "h-28" : "h-40"} />,
      };
    }
    case "cashflow": {
      const data = glances.cashflow;
      if (!data) return null;
      const settled = data.openCount === 0;
      return {
        value: <Amount cents={Math.round((settled ? data.paidTotal : data.openTotal) * 100)} hidden={hideAmounts} />,
        caption: settled ? (
          t("dashboard.cashflow.chartCaption")
        ) : (
          <>
            {plural("dashboard.cashflow.open", data.openCount)}
            {data.overdueCount > 0 && (
              <span className="whitespace-nowrap text-destructive"> · {t("dashboard.cashflow.overdue", { count: String(data.overdueCount) })}</span>
            )}
          </>
        ),
        visual: <Bars values={data.months.map((month) => month.paid)} label={t("dashboard.cashflow.chart")} />,
        mini: (
          <div className="hidden h-12 w-20 shrink-0 sm:block lg:hidden xl:block">
            <Bars values={data.months.slice(-6).map((month) => month.paid)} label={t("dashboard.cashflow.chartHalfYear")} />
          </div>
        ),
      };
    }
    case "recipes": {
      const data = glances.recipes;
      if (!data) return null;
      const stats = [
        ["dashboard.recipes.toTry", data.toTry],
        ["dashboard.recipes.recipes", data.recipes],
        ["dashboard.recipes.wineCount", data.wines],
      ] as const;
      if (!data.suggestion) return { value: plural("dashboard.recipes.count", data.recipes), caption: plural("dashboard.recipes.wines", data.wines) };
      const { name, kitchen, cookingTime } = data.suggestion;
      const details = [kitchen, cookingTime ? t("dashboard.recipes.minutes", { count: String(cookingTime) }) : null].filter(Boolean).join(" · ");
      return {
        value: <span className={cn("line-clamp-2 leading-tight text-balance", size === "small" && "text-base lg:text-xl", size === "wide" && "text-lg lg:text-2xl")}>{name}</span>,
        caption: size === "small" || !details ? t("dashboard.recipes.try") : `${t("dashboard.recipes.try")} ${details}`,
        visual: (
          <dl className="flex w-full flex-col justify-center gap-2.5 text-sm">
            {stats.map(([label, count]) => (
              <div key={label} className="flex items-baseline gap-2.5">
                <dt className="min-w-0 flex-1 truncate text-muted-foreground">{t(label)}</dt>
                <dd className="font-medium tabular-nums">{count}</dd>
              </div>
            ))}
          </dl>
        ),
      };
    }
    case "minor":
      return glances.minor ? minorContent(glances.minor) : null;
    case "minecraft":
      return glances.minecraft ? minecraftContent(glances.minecraft, context) : null;
    case "resume": {
      const data = glances.resume;
      if (!data) return null;
      if (!data.latest) return { value: t("dashboard.resume.none"), mini: <PagePeek />, visual: <PagePeek /> };
      const updated = parseDateString(data.latest.updatedAt).toLocaleDateString("nl-NL", {
        day: "numeric",
        month: "short",
        timeZone: "Europe/Amsterdam",
      });
      return {
        value: plural("dashboard.resume.count", data.count),
        caption: t("dashboard.resume.updated", { date: updated }),
        visual: <PagePeek />,
        mini: size === "small" ? <span className="hidden sm:block lg:hidden xl:block"><PagePeek /></span> : undefined,
      };
    }
    case "pulse": {
      const data = glances.pulse;
      if (!data) return null;
      const days = Math.floor(data.uptimeSeconds / 86_400);
      const uptime =
        days > 0
          ? plural("dashboard.pulse.up.days", days)
          : t("dashboard.pulse.up.hours", { count: String(Math.floor(data.uptimeSeconds / 3600)) });
      return {
        value: uptime,
        caption: t("dashboard.pulse.uptime"),
        visual: (
          <div className="flex size-full flex-col justify-center gap-4">
            <Meter label={t("dashboard.pulse.load")} percent={data.loadPercent} />
            <Meter label={t("dashboard.pulse.memory")} percent={data.memoryPercent} />
            {size !== "wide" && (
              <p className="text-xs text-muted-foreground">{plural("dashboard.pulse.users", data.totalUsers)}</p>
            )}
          </div>
        ),
      };
    }
    default:
      return null;
  }
}

/** Oversized glyph that fills a tile with nothing to draw. */
export function Watermark({ id, large }: { id: ModuleId; large: boolean }) {
  return (
    <span aria-hidden="true" className={cn("absolute -z-1 text-(--module-color)/12", large ? "-right-8 -bottom-12" : "-right-5 -bottom-6")}>
      <ModuleIcon id={id} className={large ? "size-64 stroke-[1.5]" : "size-32"} />
    </span>
  );
}
