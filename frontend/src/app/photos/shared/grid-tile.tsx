"use client";

import { Check, CircleAlert, LoaderCircle, Play, Star } from "lucide-react";
import Image from "next/image";
import { memo, type PointerEvent, useRef } from "react";
import type { PhotoAsset } from "@backend/types/photos";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatDuration, formatShortDay } from "./format";

export interface GridTileProps {
  asset: PhotoAsset;
  width: number;
  height: number;
  src: string;
  selected: boolean;
  selecting: boolean;
  selectable: boolean;
  onActivate: (id: string, shift: boolean) => void;
  onSelect: (id: string, shift: boolean) => void;
  onToggleFavorite?: (id: string) => void;
}

function useLongPress(onLongPress: () => void) {
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const fired = useRef(false);
  const origin = useRef({ x: 0, y: 0 });
  const stop = () => {
    if (timer.current) clearTimeout(timer.current);
    timer.current = null;
  };
  return {
    consume: () => {
      const value = fired.current;
      fired.current = false;
      return value;
    },
    handlers: {
      onPointerDown: (event: PointerEvent) => {
        fired.current = false;
        if (event.pointerType === "mouse") return;
        origin.current = { x: event.clientX, y: event.clientY };
        stop();
        timer.current = setTimeout(() => {
          fired.current = true;
          navigator.vibrate?.(10);
          onLongPress();
        }, 450);
      },
      onPointerMove: (event: PointerEvent) => {
        if (Math.hypot(event.clientX - origin.current.x, event.clientY - origin.current.y) > 10) stop();
      },
      onPointerUp: stop,
      onPointerCancel: stop,
      onPointerLeave: stop,
    },
  };
}

export const GridTile = memo(function GridTile(props: GridTileProps) {
  const { asset, selected, selecting, selectable } = props;
  const press = useLongPress(() => selectable && props.onSelect(asset.id, false));
  const label = t(asset.kind === "video" ? "photos.openVideo" : "photos.openPhoto", {
    date: formatShortDay(asset.takenAt),
  });

  return (
    <div
      className="group relative shrink-0 overflow-hidden rounded bg-zinc-900 select-none [-webkit-touch-callout:none]"
      style={{ width: props.width, height: props.height, backgroundColor: asset.tint ?? undefined }}
    >
      <button
        type="button"
        aria-label={label}
        aria-pressed={selecting ? selected : undefined}
        data-asset={asset.id}
        {...press.handlers}
        onContextMenu={(event) => selectable && event.preventDefault()}
        onClick={(event) => {
          if (!press.consume()) props.onActivate(asset.id, event.shiftKey);
        }}
        className="absolute inset-0 cursor-pointer focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand"
      >
        {asset.status === "ready" ? (
          <Image
            src={props.src}
            alt=""
            fill
            unoptimized
            draggable={false}
            className={cn("object-cover transition-transform motion-reduce:transition-none", selected && "scale-90 rounded-lg")}
          />
        ) : (
          <span className="grid size-full place-items-center text-white/80">
            {asset.status === "pending" ? (
              <LoaderCircle aria-label={t("photos.processing")} className="size-6 animate-spin motion-reduce:animate-none" />
            ) : (
              <CircleAlert aria-label={t("photos.processingFailed")} className="size-6" />
            )}
          </span>
        )}
      </button>
      {selectable && (
        <button
          type="button"
          aria-label={t(selected ? "photos.deselect" : "photos.select")}
          aria-pressed={selected}
          data-theme={selected ? undefined : "dark"}
          onClick={(event) => props.onSelect(asset.id, event.shiftKey)}
          className={cn(
            "absolute top-0 left-0 grid size-11 cursor-pointer place-items-center",
            !selecting && "pointer-events-none opacity-0 group-hover:pointer-events-auto group-hover:opacity-100 focus-visible:opacity-100 pointer-coarse:hidden",
          )}
        >
          <span
            className={cn(
              "grid size-6 place-items-center rounded-full border-2 border-white drop-shadow",
              selected ? "border-brand bg-brand text-zinc-950" : "bg-black/30",
            )}
          >
            {selected && <Check className="size-4" strokeWidth={3} />}
          </span>
        </button>
      )}
      {props.onToggleFavorite && !selecting && (
        <button
          type="button"
          aria-label={t(asset.favorite ? "photos.unfavorite" : "photos.favorite")}
          aria-pressed={asset.favorite}
          data-theme="dark"
          onClick={() => props.onToggleFavorite?.(asset.id)}
          className={cn(
            "absolute top-0 right-0 grid size-11 cursor-pointer place-items-center drop-shadow-[0_1px_3px_rgba(0,0,0,0.75)]",
            asset.favorite ? "text-brand" : "text-white",
          )}
        >
          <Star className="size-5" fill={asset.favorite ? "currentColor" : "none"} />
        </button>
      )}
      {!props.onToggleFavorite && asset.favorite && (
        <Star data-theme="dark" className="pointer-events-none absolute top-2 right-2 size-4 text-brand" fill="currentColor" />
      )}
      {asset.guestName && !asset.hasLive && asset.kind === "image" && (
        <span data-theme="dark" className="pointer-events-none absolute bottom-1.5 left-1.5 max-w-[calc(100%-0.75rem)] truncate rounded-md bg-black/70 px-1.5 py-0.5 text-xs text-white">
          {t("photos.fromGuest", { name: asset.guestName })}
        </span>
      )}
      {(asset.kind === "video" || asset.hasLive) && (
        <span data-theme="dark" className="pointer-events-none absolute bottom-1.5 left-1.5 flex items-center gap-1 rounded-md bg-black/70 px-1.5 py-0.5 text-xs text-white">
          {asset.kind === "video" ? (
            <>
              <Play className="size-3" fill="currentColor" />
              {asset.durationMs !== null && formatDuration(asset.durationMs)}
            </>
          ) : (
            t("photos.live")
          )}
        </span>
      )}
    </div>
  );
});
