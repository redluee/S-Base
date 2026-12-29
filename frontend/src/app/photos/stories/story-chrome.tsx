"use client";

import { Pause, Play, Star, Volume2, VolumeX, X } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { IconButton } from "../shared/icon-button";

export function StoryTop({
  title,
  subtitle,
  count,
  index,
  progress,
  paused,
  muted,
  hasSound,
  onPause,
  onMute,
  onClose,
}: {
  title: string;
  subtitle: string;
  count: number;
  index: number;
  progress: number;
  paused: boolean;
  muted: boolean;
  hasSound: boolean;
  onPause: () => void;
  onMute: () => void;
  onClose: () => void;
}) {
  return (
    <div className="absolute inset-x-0 top-0 bg-gradient-to-b from-black/70 to-transparent px-3 pt-[calc(0.6rem+env(safe-area-inset-top))] pb-6">
      <div aria-hidden="true" className="flex gap-1">
        {Array.from({ length: count }, (_, item) => (
          <span key={item} className="h-[3px] flex-1 overflow-hidden rounded-full bg-white/30">
            <span
              className="block h-full origin-left bg-white"
              style={{ transform: `scaleX(${item < index ? 1 : item > index ? 0 : progress})` }}
            />
          </span>
        ))}
      </div>
      <div className="mt-1.5 flex items-center gap-1">
        <div className="min-w-0 flex-1 pl-1">
          <p className="truncate text-sm font-semibold">{title}</p>
          <p className="truncate text-xs text-zinc-200">{subtitle}</p>
        </div>
        <span className="sr-only" aria-live="polite">
          {t("photos.position", { index: String(index + 1), total: String(count) })}
        </span>
        <IconButton label={t(paused ? "photos.play" : "photos.pause")} onClick={onPause}>
          {paused ? <Play className="size-5" fill="currentColor" /> : <Pause className="size-5" fill="currentColor" />}
        </IconButton>
        {hasSound && (
          <IconButton label={t(muted ? "photos.unmute" : "photos.mute")} onClick={onMute}>
            {muted ? <VolumeX className="size-5" /> : <Volume2 className="size-5" />}
          </IconButton>
        )}
        <IconButton label={t("photos.close")} onClick={onClose}>
          <X className="size-6" />
        </IconButton>
      </div>
    </div>
  );
}

export function StoryBottom({
  favorite,
  onFavorite,
  onView,
}: {
  favorite: boolean;
  onFavorite: () => void;
  onView?: () => void;
}) {
  return (
    <div className="absolute inset-x-0 bottom-0 flex items-center justify-between gap-3 bg-gradient-to-t from-black/70 to-transparent px-3 pt-8 pb-[calc(0.75rem+env(safe-area-inset-bottom))]">
      <IconButton
        label={t(favorite ? "photos.unfavorite" : "photos.favorite")}
        aria-pressed={favorite}
        onClick={onFavorite}
        className={cn("size-12", favorite && "text-brand")}
      >
        <Star className="size-6" fill={favorite ? "currentColor" : "none"} />
      </IconButton>
      {onView && (
        <button type="button" onClick={onView} className="min-h-11 cursor-pointer rounded-full bg-white px-5 text-sm font-medium text-zinc-900">
          {t("photos.viewEvent")}
        </button>
      )}
    </div>
  );
}
