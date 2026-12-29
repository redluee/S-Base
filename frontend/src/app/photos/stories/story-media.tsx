"use client";

import { useEffect, useRef } from "react";
import type { PhotoAsset } from "@backend/types/photos";
import { photoFileUrl } from "@/lib/api/photos";

export function StoryMedia({
  asset,
  muted,
  playing,
  onReady,
  onWaiting,
}: {
  asset: PhotoAsset;
  muted: boolean;
  playing: boolean;
  onReady: () => void;
  onWaiting: () => void;
}) {
  const video = useRef<HTMLVideoElement>(null);
  const image = useRef<HTMLImageElement>(null);
  const isVideo = asset.kind === "video" && asset.status === "ready";

  useEffect(() => {
    if (asset.status !== "ready" || image.current?.complete) onReady();
  }, [asset.status, onReady]);

  useEffect(() => {
    const node = video.current;
    if (!node) return;
    node.muted = muted;
    if (playing) node.play().catch(() => {});
    else node.pause();
  }, [muted, playing]);

  const fit = "pointer-events-none absolute inset-0 size-full object-contain";
  if (isVideo) {
    return (
      <video
        ref={video}
        src={photoFileUrl(asset.id, "video")}
        poster={photoFileUrl(asset.id, "screen")}
        muted
        autoPlay
        playsInline
        preload="auto"
        onPlaying={onReady}
        onCanPlay={onReady}
        onWaiting={onWaiting}
        onError={onReady}
        className={fit}
      />
    );
  }
  const source = photoFileUrl(asset.id, asset.status === "ready" ? "screen" : "thumb");
  return (
    <>
      <span
        aria-hidden="true"
        className="absolute inset-0 scale-110 bg-cover bg-center opacity-40 blur-2xl"
        style={{ backgroundImage: `url(${source})`, backgroundColor: asset.tint ?? undefined }}
      />
      <picture>
        <img ref={image} src={source} alt={asset.name} draggable={false} onLoad={onReady} onError={onReady} className={fit} />
      </picture>
    </>
  );
}
