"use client";

import { ArrowLeft, Download, Info, Star, Trash2 } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import type { PhotoVariant } from "@backend/shared/photos";
import type { PhotoAsset } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photoFileUrl, photosApi } from "@/lib/api/photos";
import { useScrollLock } from "@/components/motion/scroll-lock";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { formatShortDay, formatTime } from "../shared/format";
import { IconButton } from "../shared/icon-button";
import { useCloseOnBack, useFocusTrap, useKeyDown, useMounted } from "../shared/overlay-hooks";
import { showToast } from "../shared/toast";
import { trashWithUndo } from "../shared/trash-action";
import { DetailsPanel } from "./details-panel";
import { ViewerStage } from "./viewer-stage";

export interface PhotoViewerProps {
  assets: PhotoAsset[];
  openId: string | null;
  onClose: () => void;
  onNavigate: (id: string) => void;
  /** Receives the changed fields; a `deletedAt` value means the photo went to the trash. */
  onChange: (patch: Partial<PhotoAsset> & { id: string }) => void;
  hasMore?: boolean;
  onLoadMore?: () => void;
  guest?: { fileUrl: (id: string, variant: PhotoVariant, download?: boolean) => string; allowDownload: boolean };
}

export function PhotoViewer(props: PhotoViewerProps) {
  const mounted = useMounted();
  const index = props.assets.findIndex((asset) => asset.id === props.openId);
  if (!mounted || index < 0) return null;
  return createPortal(<Viewer {...props} index={index} />, document.body);
}

function Viewer({ index, ...props }: PhotoViewerProps & { index: number }) {
  const { assets, guest, hasMore, onLoadMore, onNavigate, onChange } = props;
  const asset = assets[index];
  const ref = useRef<HTMLDivElement>(null);
  const [details, setDetails] = useState(() => !guest && window.matchMedia("(min-width: 1024px)").matches);
  const [liveId, setLiveId] = useState<string | null>(null);
  const url = useCallback(
    (variant: PhotoVariant, download = false) => (guest?.fileUrl ?? photoFileUrl)(asset.id, variant, download),
    [guest, asset.id],
  );
  const close = useCloseOnBack(true, props.onClose);
  useScrollLock(true);
  useFocusTrap(ref, true);

  const previous = assets[index - 1];
  const next = assets[index + 1];
  const go = (target?: PhotoAsset) => target && onNavigate(target.id);

  useEffect(() => {
    if (hasMore && index >= assets.length - 4) onLoadMore?.();
  }, [hasMore, index, assets.length, onLoadMore]);

  useEffect(() => {
    for (const neighbour of [assets[index + 1], assets[index - 1], assets[index + 2]]) {
      if (neighbour?.status === "ready") new window.Image().src = (guest?.fileUrl ?? photoFileUrl)(neighbour.id, "screen");
    }
  }, [assets, index, guest]);

  const toggleFavorite = async () => {
    const favorite = !asset.favorite;
    onChange({ id: asset.id, favorite });
    try {
      await photosApi.updateAsset(asset.id, { favorite });
    } catch (error) {
      onChange({ id: asset.id, favorite: !favorite });
      showToast(apiErrorMessage(error, "photos.actionFailed"));
    }
  };
  const trash = async () => {
    const id = asset.id;
    const after = next ?? previous;
    if (!(await trashWithUndo([id]))) return;
    if (after) onNavigate(after.id);
    else close();
    onChange({ id, deletedAt: new Date().toISOString() });
  };

  const onKey = (event: KeyboardEvent) => {
    const target = event.target as HTMLElement;
    if (target.closest("input,textarea,select,video") || (target !== document.body && !ref.current?.contains(target))) return;
    if (event.key === "Escape") close();
    else if (event.key === "ArrowLeft") go(previous);
    else if (event.key === "ArrowRight") go(next);
    else if (event.key === "i" && !guest) setDetails((value) => !value);
    else if (event.key === "f" && !guest) void toggleFavorite();
    else return;
    event.preventDefault();
  };
  useKeyDown(onKey);

  return (
    <div
      ref={ref}
      role="dialog"
      aria-modal="true"
      aria-label={t("photos.photo")}
      tabIndex={-1}
      data-theme="dark"
      className="fixed inset-0 z-50 flex h-dvh flex-col bg-black text-white outline-none"
    >
      <div className="flex items-center gap-1 px-2 pt-[calc(0.5rem+env(safe-area-inset-top))] pb-2 lg:px-4">
        <IconButton label={t("photos.back")} onClick={close}>
          <ArrowLeft className="size-5" />
        </IconButton>
        <p className="min-w-0 flex-1 truncate text-sm">
          <span className="hidden sm:inline">{`${formatShortDay(asset.takenAt)}, ${formatTime(asset.takenAt)} · `}</span>
          {t("photos.position", { index: String(index + 1), total: String(assets.length) })}
        </p>
        {asset.hasLive && asset.status === "ready" && (
          <button
            type="button"
            aria-pressed={liveId === asset.id}
            onClick={() => setLiveId(liveId === asset.id ? null : asset.id)}
            className="min-h-11 cursor-pointer rounded-lg px-3 text-sm font-medium hover:bg-white/10 aria-pressed:text-brand"
          >
            {t("photos.live")}
          </button>
        )}
        {!guest && (
          <IconButton
            label={t(asset.favorite ? "photos.unfavorite" : "photos.favorite")}
            aria-pressed={asset.favorite}
            onClick={() => void toggleFavorite()}
            className={cn(asset.favorite && "text-brand")}
          >
            <Star className="size-5" fill={asset.favorite ? "currentColor" : "none"} />
          </IconButton>
        )}
        {(!guest || guest.allowDownload) && (
          <a
            href={url("original", true)}
            download
            aria-label={t("photos.download")}
            className="grid size-11 shrink-0 place-items-center rounded-lg hover:bg-white/10"
          >
            <Download className="size-5" />
          </a>
        )}
        {!guest && (
          <>
            <IconButton label={t("photos.details")} aria-pressed={details} onClick={() => setDetails(!details)}>
              <Info className="size-5" />
            </IconButton>
            <IconButton label={t("photos.toTrash")} onClick={() => void trash()}>
              <Trash2 className="size-5" />
            </IconButton>
          </>
        )}
      </div>
      <div className="flex min-h-0 flex-1 flex-col lg:flex-row">
        <ViewerStage
          key={asset.id}
          asset={asset}
          url={url}
          live={liveId === asset.id}
          onLiveEnd={() => setLiveId(null)}
          previous={Boolean(previous)}
          next={Boolean(next)}
          onSwipe={(swipe) => (swipe === "close" ? close() : go(swipe === "next" ? next : previous))}
        />
        {details && !guest && <DetailsPanel assetId={asset.id} onChange={onChange} onClose={() => setDetails(false)} />}
      </div>
    </div>
  );
}
