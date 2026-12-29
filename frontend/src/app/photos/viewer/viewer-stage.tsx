"use client";

import { ChevronLeft, ChevronRight, CircleAlert, LoaderCircle } from "lucide-react";
import Image from "next/image";
import type { PhotoVariant } from "@backend/shared/photos";
import type { PhotoAsset } from "@backend/types/photos";
import { t } from "@/lib/lang";
import type { Swipe } from "./gesture";
import { useStageGestures } from "./use-stage-gestures";

export interface StageProps {
  asset: PhotoAsset;
  url: (variant: PhotoVariant) => string;
  live: boolean;
  onLiveEnd: () => void;
  onSwipe: (swipe: Exclude<Swipe, null>) => void;
  previous: boolean;
  next: boolean;
}

export function ViewerStage({ asset, url, live, onLiveEnd, onSwipe, previous, next }: StageProps) {
  const { ref, zoom, drag, handlers } = useStageGestures(asset.kind === "image", onSwipe);
  const transform = `translate(${zoom.x + drag.x}px, ${zoom.y + drag.y}px) scale(${zoom.scale})`;

  return (
    <div ref={ref} {...handlers} className="relative min-h-0 min-w-0 flex-1 touch-none overflow-hidden select-none">
      <div className="absolute inset-0 md:inset-x-16" style={{ transform }}>
        {asset.status !== "ready" ? (
          <div className="grid size-full place-content-center justify-items-center gap-3 text-sm text-zinc-400">
            {asset.status === "pending" ? (
              <LoaderCircle className="size-8 animate-spin motion-reduce:animate-none" />
            ) : (
              <CircleAlert className="size-8" />
            )}
            {t(asset.status === "pending" ? "photos.processing" : "photos.processingFailed")}
          </div>
        ) : asset.kind === "video" ? (
          <video
            key={asset.id}
            src={url("video")}
            poster={url("screen")}
            controls
            autoPlay
            playsInline
            className="size-full object-contain"
          />
        ) : (
          <>
            <Image src={url("screen")} alt={asset.name} fill unoptimized draggable={false} className="object-contain" />
            {live && (
              <video
                src={url("live")}
                autoPlay
                playsInline
                onEnded={onLiveEnd}
                onError={onLiveEnd}
                className="absolute inset-0 size-full object-contain"
              />
            )}
          </>
        )}
      </div>
      {previous && <Arrow side="left" label={t("photos.previous")} onClick={() => onSwipe("previous")} />}
      {next && <Arrow side="right" label={t("photos.next")} onClick={() => onSwipe("next")} />}
    </div>
  );
}

function Arrow({ side, label, onClick }: { side: "left" | "right"; label: string; onClick: () => void }) {
  const Icon = side === "left" ? ChevronLeft : ChevronRight;
  return (
    <button
      type="button"
      aria-label={label}
      onClick={onClick}
      className={`absolute top-1/2 hidden size-11 -translate-y-1/2 cursor-pointer place-items-center rounded-full bg-zinc-800/85 text-white md:grid ${side === "left" ? "left-2" : "right-2"}`}
    >
      <Icon className="size-5" />
    </button>
  );
}
