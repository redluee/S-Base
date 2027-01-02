"use client";

import Image from "next/image";
import { Minus, Plus } from "lucide-react";
import { useEffect, useMemo, useRef, useState } from "react";
import type { PhotoMapPlace } from "@backend/types/photos";
import { photoFileUrl } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { clusterPins, type Cluster } from "./map-view";
import { useMapGestures } from "./use-map-gestures";
import { loadWorld, projection, type WorldShapes } from "./world-shapes";

const control = "flex size-11 items-center justify-center rounded-lg bg-popover ring-1 ring-foreground/10 hover:bg-white/10 focus-visible:ring-3 focus-visible:ring-ring/50";

export function WorldMap({ places, selected, onSelect }: { places: PhotoMapPlace[]; selected: string | null; onSelect: (ids: string[]) => void }) {
  const ref = useRef<HTMLDivElement>(null);
  const [world, setWorld] = useState<WorldShapes | null>(null);
  const [failed, setFailed] = useState(false);
  const pins = useMemo(
    () =>
      places.flatMap((place) => {
        if (place.lat === null || place.lon === null) return [];
        const [x, y] = projection([place.lon, place.lat])!;
        return [{ id: place.id, x, y, count: place.count }];
      }),
    [places],
  );
  const { view, handlers, zoom, zoomTo } = useMapGestures(ref, pins);
  const byId = useMemo(() => new Map(places.map((place) => [place.id, place])), [places]);

  useEffect(() => {
    loadWorld().then(setWorld, () => setFailed(true));
  }, []);

  const open = (cluster: Cluster) => {
    onSelect(cluster.ids);
    if (cluster.ids.length > 1) zoomTo(cluster, 2.5);
  };

  return (
    <div className="relative">
      <div ref={ref} {...handlers} className="relative h-[55dvh] min-h-72 cursor-grab touch-none overflow-hidden rounded-2xl bg-[oklch(0.13_0_0)] light:bg-[oklch(0.89_0.015_240)] ring-1 ring-foreground/10 select-none active:cursor-grabbing sm:h-[65dvh]">
        <svg aria-hidden="true" className="absolute inset-0 size-full">
          {view && world && (
            <g transform={`translate(${view.x} ${view.y}) scale(${view.scale})`}>
              <path d={world.land} className="fill-card" />
              <path d={world.borders} fill="none" vectorEffect="non-scaling-stroke" className="stroke-foreground/15" />
            </g>
          )}
        </svg>
        {!world && <p role="status" className="absolute inset-0 flex items-center justify-center text-sm text-muted-foreground">{t(failed ? "photos.map.failed" : "photos.loading")}</p>}
        {view &&
          clusterPins(pins, view.scale).map((cluster) => {
            const place = byId.get(cluster.key)!;
            const active = selected !== null && cluster.ids.includes(selected);
            return (
              <button
                key={cluster.key}
                type="button"
                draggable={false}
                onClick={() => open(cluster)}
                aria-label={t("photos.map.pin", { place: place.name, count: String(cluster.count) })}
                aria-pressed={active}
                className="absolute size-13 -translate-x-1/2 -translate-y-1/2 rounded-full focus-visible:ring-3 focus-visible:ring-ring"
                style={{ left: cluster.x * view.scale + view.x, top: cluster.y * view.scale + view.y }}
              >
                <span className={cn("relative block size-full overflow-hidden rounded-full border-2 bg-secondary", active ? "border-brand" : "border-white")}>
                  {place.cover && <Image src={photoFileUrl(place.cover.id, "thumb")} alt="" fill unoptimized draggable={false} className="object-cover" />}
                </span>
                <span className="absolute -top-1 -right-2 min-w-6 rounded-full bg-white px-1.5 text-xs leading-5 font-semibold text-zinc-950 tabular-nums">{cluster.count}</span>
              </button>
            );
          })}
      </div>
      <div className="absolute right-3 bottom-3 flex flex-col gap-2">
        <button type="button" className={control} aria-label={t("photos.map.zoomIn")} onClick={() => zoom(2)}>
          <Plus className="size-5" />
        </button>
        <button type="button" className={control} aria-label={t("photos.map.zoomOut")} onClick={() => zoom(0.5)}>
          <Minus className="size-5" />
        </button>
      </div>
    </div>
  );
}
