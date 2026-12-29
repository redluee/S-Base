import { t } from "@/lib/lang";
import { formatDayMonth, parseLocal } from "./format";

export interface TitleSource {
  title: string | null;
  startAt: string;
  endAt: string;
  places: string[];
  status?: "suggested" | "confirmed" | "dismissed";
}

const DAY = 86_400_000;

function spanDays(startAt: string, endAt: string): number {
  return Math.round((parseLocal(endAt.slice(0, 10)).getTime() - parseLocal(startAt.slice(0, 10)).getTime()) / DAY) + 1;
}

function isWeekend(startAt: string, days: number): boolean {
  const weekday = parseLocal(startAt).getUTCDay();
  return days <= 3 && ((weekday === 5 && days >= 2) || (weekday === 6 && days === 2));
}

export function eventTitle(source: TitleSource): string {
  const given = source.title?.trim();
  const [start, end] = source.startAt <= source.endAt ? [source.startAt, source.endAt] : [source.endAt, source.startAt];
  const days = spanDays(start, end);
  const place = source.places[0];
  // A suggested occasion carries only its place name; say when it was as well.
  const onlyPlace = source.status === "suggested" && days === 1 && given === place;
  if (given && !onlyPlace) return given;
  if (!place) {
    return days === 1
      ? t("photos.titleDate", { date: formatDayMonth(start) })
      : t("photos.titleDates", { date: formatDayMonth(start), days: String(days) });
  }
  if (days === 1) {
    const hour = parseLocal(start).getUTCHours();
    return t(hour >= 17 ? "photos.titleEvening" : "photos.titleDay", { place });
  }
  return t(isWeekend(start, days) ? "photos.titleWeekend" : "photos.titleTrip", { place });
}
