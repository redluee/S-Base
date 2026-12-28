"use client";

import { useState } from "react";
import type { PhotoTimeline } from "@backend/types/photos";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { PageTitle } from "./shared/states";
import { AllView } from "./timeline/all-view";
import { FlashbackCards } from "./timeline/flashback-cards";
import { MomentsView } from "./timeline/moments-view";
import { MonthJump, useMonths, YearMonths } from "./timeline/month-jump";
import { YearsView } from "./timeline/years-view";
import { positionUrl, type TimelinePosition, ZOOMS } from "./timeline/zoom";

export function PhotosClient({ initial, position: start }: { initial: PhotoTimeline | null; position: TimelinePosition }) {
  const [position, setPosition] = useState(start);
  const months = useMonths();
  const { zoom, month } = position;

  const go = (next: TimelinePosition) => {
    setPosition(next);
    window.history.replaceState(window.history.state, "", positionUrl(next));
    window.scrollTo({ top: 0 });
  };
  const pickMonth = (value: string | null) => go({ zoom: value ? "all" : zoom, month: value });

  return (
    <>
      <PageTitle>{t("photos.title")}</PageTitle>
      <FlashbackCards />
      <div className="mb-6 flex flex-wrap items-center justify-between gap-3">
        <div role="group" aria-label={t("photos.zoomLevel")} className="flex rounded-xl bg-card p-1">
          {ZOOMS.map((value) => (
            <button
              key={value}
              type="button"
              aria-pressed={zoom === value}
              onClick={() => go({ zoom: value, month: null })}
              className={cn(
                "min-h-11 cursor-pointer rounded-lg px-4 text-sm font-medium",
                zoom === value ? "bg-white text-zinc-950" : "text-zinc-300",
              )}
            >
              {t(`photos.zoom.${value}`)}
            </button>
          ))}
        </div>
        <MonthJump months={months} month={month} onPick={pickMonth} />
      </div>
      {zoom === "years" && (
        <YearsView onPick={(year) => go({ zoom: "all", month: months.find((m) => m.month.startsWith(year))?.month ?? null })} />
      )}
      {zoom === "moments" && <MomentsView initial={initial} />}
      {zoom === "all" && (
        <>
          {month && <YearMonths months={months} month={month} onPick={pickMonth} />}
          <AllView key={month ?? "all"} month={month} />
        </>
      )}
    </>
  );
}
