import { KOR_LIMIT, type KorLevel, korLevel, sumAmounts } from "@backend/shared/cashflow";
import type { CashflowKorStatus } from "@/lib/api";
import type { Hue } from "../hues";

const LEVEL_HUES: Record<KorLevel, Hue> = { ok: "green", near: "yellow", over: "danger" };

export interface KorMeter {
  year: number;
  turnover: number;
  level: KorLevel;
  hue: Hue;
  /** How far the limit still is, or how far it was passed. */
  distance: number;
  /** Of the limit, never more than all of it. */
  percentage: number;
}

export type KorState = "on" | "ended" | "off";

/** Whether new invoices fall under the KOR. It ends by itself when the limit is passed, also while it is still switched on. */
export const korState = ({ usesKor, isActive }: Pick<CashflowKorStatus, "usesKor" | "isActive">): KorState => {
  if (!usesKor) return "off";
  return isActive ? "on" : "ended";
};

/** How much of the limit of the KOR is used: of this year, or of the year in which invoices still lack their btw. */
export function korMeter({ years, notice }: Pick<CashflowKorStatus, "years" | "notice">, currentYear: number): KorMeter {
  const year = notice?.year ?? currentYear;
  const turnover = years.find((entry) => entry.year === year)?.turnover ?? 0;
  const level = korLevel(turnover);
  return {
    year,
    turnover,
    level,
    hue: LEVEL_HUES[level],
    distance: Math.abs(sumAmounts([KOR_LIMIT, -turnover])),
    percentage: Math.min(Math.max((turnover / KOR_LIMIT) * 100, 0), 100),
  };
}
