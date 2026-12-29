"use client";

import { ExternalLink } from "lucide-react";
import { useRouter } from "next/navigation";
import type { PhotoAsset, PhotoEvent } from "@backend/types/photos";
import { t } from "@/lib/lang";
import { CoverCard } from "../shared/cover";
import { FaceAvatar } from "../shared/faces";
import { formatRange, formatShortDay } from "../shared/format";
import { ActionButton } from "../shared/icon-button";
import { eventTitle } from "../shared/titles";
import { ChapterShell } from "./chapter-shell";

export function countLabel(count: number): string {
  return t(count === 1 ? "photos.countOne" : "photos.countMany", { count: String(count) });
}

export function ChapterEvent({
  event,
  preview,
  flipped,
  onShare,
}: {
  event: PhotoEvent;
  preview: PhotoAsset[];
  flipped: boolean;
  onShare: () => void;
}) {
  const router = useRouter();
  const title = eventTitle(event);
  const cover = event.cover ?? preview[0];
  const rest = preview.filter((asset) => asset.id !== cover?.id).slice(0, 3);
  const open = () => router.push(`/photos/event/${event.id}`);
  const names = event.people.map((person) => person.name).filter(Boolean);

  return (
    <ChapterShell date={formatRange(event.startAt, event.endAt)} dot="bg-white">
      <div className={`flex flex-wrap gap-1 overflow-hidden rounded-xl ${flipped ? "flex-row-reverse" : ""}`}>
        <CoverCard
          asset={cover}
          large
          label={t("photos.openEvent", { title })}
          onClick={open}
          className="h-[clamp(270px,34vw,430px)] flex-[2.4_1_min(440px,100%)]"
        >
          <span className="absolute right-4 bottom-4 left-4 flex flex-col gap-2 md:bottom-6 md:left-7">
            <span className="text-2xl leading-tight font-semibold text-balance md:text-4xl">{title}</span>
            <span className="text-sm text-zinc-200">
              {[event.places.join(", "), countLabel(event.count)].filter(Boolean).join(" · ")}
            </span>
          </span>
        </CoverCard>
        {rest.length > 0 && (
          <div className="grid min-h-52 flex-[1_1_220px] auto-rows-fr grid-cols-2 gap-1">
            {rest.map((asset, index) => (
              <CoverCard
                key={asset.id}
                asset={asset}
                label={t("photos.openPhotoOf", { title, date: formatShortDay(asset.takenAt) })}
                onClick={open}
                className={index === 0 || rest.length === 2 ? "col-span-2 min-h-24" : "min-h-24"}
              />
            ))}
          </div>
        )}
      </div>
      <div className="mt-2.5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2.5">
          {event.people.length > 0 && (
            <div className="flex pl-2">
              {event.people.slice(0, 5).map((person) => (
                <FaceAvatar key={person.id} person={person} className="-ml-2 border-2 border-black" />
              ))}
            </div>
          )}
          <span className="truncate text-sm text-zinc-400">{names.join(", ")}</span>
        </div>
        <ActionButton tone="outline" onClick={onShare}>
          <ExternalLink />
          {t(event.shared ? "photos.shared" : "photos.share")}
        </ActionButton>
      </div>
    </ChapterShell>
  );
}
