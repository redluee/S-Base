"use client";

import { ArrowLeft, Check, ExternalLink, Image as ImageIcon, Play, Scissors, Upload } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import type { PhotoEvent } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useServerState } from "@/lib/use-server-state";
import { ShareDialog } from "../../share/share-dialog";
import { FaceAvatar } from "../../shared/faces";
import { toggleFavorite } from "../../shared/favorite";
import { formatShortDay } from "../../shared/format";
import { ActionButton } from "../../shared/icon-button";
import { onPhotosChanged } from "../../shared/photos-bus";
import { PhotoGrid } from "../../shared/photo-grid";
import { SelectionBar, type SelectionAction } from "../../shared/selection-bar";
import { EmptyState, LoadError, Loading } from "../../shared/states";
import { eventTitle } from "../../shared/titles";
import { showToast } from "../../shared/toast";
import { usePhotoPages } from "../../shared/use-photo-pages";
import { useSelection } from "../../shared/use-selection";
import { StoryPlayer } from "../../stories/story-player";
import { openUpload, setUploadTarget } from "../../upload/upload-store";
import { PhotoViewer } from "../../viewer/photo-viewer";
import { eventDays } from "./event-days";
import { EventHero } from "./event-hero";
import { EventMenu, useSplit } from "./event-menu";

export function EventClient({ initial }: { initial: PhotoEvent }) {
  const router = useRouter();
  const id = initial.id;
  const [event, setEvent] = useServerState(initial);
  const [openId, setOpenId] = useState<string | null>(null);
  const [playing, setPlaying] = useState(false);
  const [sharing, setSharing] = useState(false);
  const pages = usePhotoPages((cursor) => photosApi.assets({ cursor, eventId: id, limit: 500 }));
  const selection = useSelection();
  const split = useSplit(id);
  const { ordered, days } = eventDays(pages.assets);
  const order = ordered.map((asset) => asset.id);
  const { hasMore, loading, error, loadMore } = pages;

  useEffect(() => {
    if (hasMore && !loading && !error) loadMore();
  }, [hasMore, loading, error, loadMore]);

  useEffect(() => {
    setUploadTarget(id);
    const off = onPhotosChanged(() => {
      // A merge or move can empty this event, after which it no longer exists.
      photosApi.event(id).then(setEvent, (reason) => showToast(apiErrorMessage(reason, "photos.loadFailed")));
    });
    return () => {
      off();
      setUploadTarget(undefined);
    };
  }, [id, setEvent]);

  const update = async (body: Parameters<typeof photosApi.updateEvent>[1], message: string) => {
    try {
      setEvent(await photosApi.updateEvent(id, body));
      showToast(message);
    } catch (reason) {
      showToast(apiErrorMessage(reason, "photos.actionFailed"));
    }
  };

  const single: SelectionAction[] =
    selection.count === 1
      ? [
          {
            key: "cover",
            label: t("photos.setCover"),
            icon: <ImageIcon className="size-5" />,
            onRun: ([assetId]) => {
              selection.clear();
              void update({ coverId: assetId }, t("photos.coverSaved"));
            },
          },
          {
            key: "split",
            label: t("photos.splitHere"),
            icon: <Scissors className="size-5" />,
            onRun: ([assetId]) => {
              const asset = ordered.find((candidate) => candidate.id === assetId);
              selection.clear();
              if (asset) void split(asset.takenAt);
            },
          },
        ]
      : [];

  return (
    <>
      <Link href="/photos" className="mb-2 -ml-1 inline-flex min-h-11 items-center gap-2 rounded-lg px-2 text-sm font-medium">
        <ArrowLeft className="size-5" />
        {t("photos.backToTimeline")}
      </Link>
      <EventHero event={event} onSaved={setEvent} />
      {event.status === "suggested" && (
        <div className="mb-4 flex flex-wrap items-center gap-2 rounded-xl bg-card p-3">
          <p className="mr-auto text-sm text-zinc-300">{t("photos.belongsTogether")}</p>
          <ActionButton tone="primary" onClick={() => void update({ status: "confirmed", title: eventTitle(event) }, t("photos.eventKept"))}>
            <Check />
            {t("photos.keepEvent")}
          </ActionButton>
          <ActionButton
            tone="outline"
            onClick={() => void update({ status: "dismissed" }, t("photos.eventDismissed")).then(() => router.push("/photos"))}
          >
            {t("photos.noEvent")}
          </ActionButton>
        </div>
      )}
      <div className="mb-8 flex flex-wrap items-center justify-between gap-3.5">
        <ul className="flex flex-wrap gap-3.5">
          {event.people.map((person) => (
            <li key={person.id}>
              <Link href={`/photos/search?q=${encodeURIComponent(person.name ?? "")}`} className="flex min-h-11 items-center gap-2 text-sm">
                <FaceAvatar person={person} className="size-9" />
                {person.name}
              </Link>
            </li>
          ))}
        </ul>
        <div className="flex flex-wrap gap-2">
          <ActionButton tone="primary" onClick={() => setSharing(true)}>
            <ExternalLink />
            {t(event.shared ? "photos.shared" : "photos.share")}
          </ActionButton>
          <ActionButton onClick={() => openUpload(id)}>
            <Upload />
            {t("photos.addPhotos")}
          </ActionButton>
          <ActionButton onClick={() => setPlaying(true)} disabled={ordered.length === 0}>
            <Play />
            {t("photos.slideshow")}
          </ActionButton>
          <EventMenu event={event} days={days} />
        </div>
      </div>
      {error && <LoadError message={error} onRetry={pages.reload} />}
      {loading && ordered.length === 0 && <Loading />}
      {!loading && !error && ordered.length === 0 && <EmptyState title={t("photos.eventEmpty")} />}
      <div className="flex flex-wrap gap-x-6 gap-y-8">
        {days.map((day) => (
          <section key={day.date} className="min-w-0 flex-[1_1_min(400px,100%)]">
            <h2 className="mb-3 text-base font-semibold text-white">
              {formatShortDay(day.date)} <span className="font-normal text-zinc-400">{day.places.join(", ")}</span>
            </h2>
            <PhotoGrid
              assets={day.assets}
              order={order}
              onOpen={setOpenId}
              selection={selection}
              onToggleFavorite={(assetId) => toggleFavorite(pages.assets, assetId, pages.update)}
            />
          </section>
        ))}
      </div>
      <PhotoViewer
        assets={ordered}
        openId={openId}
        onClose={() => setOpenId(null)}
        onNavigate={setOpenId}
        onChange={({ id: assetId, ...patch }) => pages.update([assetId], patch)}
      />
      {playing && (
        <StoryPlayer
          stories={[{ id, title: eventTitle(event), subtitle: days.length ? formatShortDay(days[0].date) : "", assets: ordered }]}
          onClose={() => setPlaying(false)}
          onFavorite={(assetId, favorite) => pages.update([assetId], { favorite })}
        />
      )}
      {sharing && (
        <ShareDialog
          event={event}
          onClose={() => setSharing(false)}
          onChange={(shared) => setEvent((current) => ({ ...current, shared }))}
        />
      )}
      <SelectionBar selection={selection} actions={{ update: pages.update, remove: pages.remove, reload: pages.reload, extra: single }} />
    </>
  );
}
