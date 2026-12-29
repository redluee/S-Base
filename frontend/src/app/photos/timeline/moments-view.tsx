"use client";

import { useState } from "react";
import type { PhotoEvent, PhotoTimeline } from "@backend/types/photos";
import { t } from "@/lib/lang";
import { ShareDialog } from "../share/share-dialog";
import { SelectionBar } from "../shared/selection-bar";
import { EmptyState, LoadError, Loading } from "../shared/states";
import { useReachEnd } from "../shared/use-near";
import { useSelection } from "../shared/use-selection";
import { PhotoViewer } from "../viewer/photo-viewer";
import { ChapterEvent } from "./chapter-event";
import { ChapterEveryday } from "./chapter-everyday";
import { ChapterSuggestion } from "./chapter-suggestion";
import { useTimeline } from "./use-timeline";

export function MomentsView({ initial }: { initial: PhotoTimeline | null }) {
  const { timeline, error, reload, loadMore, update, remove } = useTimeline(initial);
  const selection = useSelection();
  const [sharing, setSharing] = useState<PhotoEvent | null>(null);
  const [open, setOpen] = useState<{ eventId: string; assetId: string } | null>(null);
  const sentinel = useReachEnd(Boolean(timeline?.next), () => void loadMore(), timeline?.chapters.length);

  if (!timeline) return error ? <LoadError message={error} onRetry={() => void reload()} /> : <Loading />;
  if (timeline.chapters.length === 0) {
    return <EmptyState title={t("photos.emptyTitle")}>{t("photos.emptyText")}</EmptyState>;
  }
  const suggested = timeline.chapters.find(
    (chapter) => chapter.type === "event" && chapter.event.id === open?.eventId,
  );

  return (
    <>
      {timeline.chapters.map((chapter, index) => {
        if (chapter.type === "everyday") {
          return <ChapterEveryday key={`day-${chapter.startAt}-${chapter.endAt}`} {...chapter} selection={selection} update={update} />;
        }
        if (chapter.event.status === "suggested") {
          return (
            <ChapterSuggestion
              key={chapter.event.id}
              event={chapter.event}
              preview={chapter.preview}
              onOpenPhoto={(assetId) => setOpen({ eventId: chapter.event.id, assetId })}
            />
          );
        }
        return (
          <ChapterEvent
            key={chapter.event.id}
            event={chapter.event}
            preview={chapter.preview}
            flipped={index % 2 === 1}
            onShare={() => setSharing(chapter.event)}
          />
        );
      })}
      {timeline.next && <div ref={sentinel} className="h-10">{!error && <Loading />}</div>}
      {error && <LoadError message={error} onRetry={() => void loadMore()} />}
      <PhotoViewer
        assets={suggested?.preview ?? []}
        openId={open?.assetId ?? null}
        onClose={() => setOpen(null)}
        onNavigate={(assetId) => setOpen((current) => current && { ...current, assetId })}
        onChange={({ id, ...patch }) => update([id], patch)}
      />
      {sharing && <ShareDialog event={sharing} onClose={() => setSharing(null)} onChange={() => void reload()} />}
      <SelectionBar selection={selection} actions={{ update, remove, reload: () => void reload() }} />
    </>
  );
}
