"use client";

import { Check } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import type { PhotoAsset, PhotoEvent } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { CoverCard } from "../shared/cover";
import { formatRange, formatShortDay } from "../shared/format";
import { ActionButton } from "../shared/icon-button";
import { notifyPhotosChanged } from "../shared/photos-bus";
import { eventTitle } from "../shared/titles";
import { showToast } from "../shared/toast";
import { countLabel } from "./chapter-event";
import { ChapterShell } from "./chapter-shell";

export function ChapterSuggestion({
  event,
  preview,
  onOpenPhoto,
}: {
  event: PhotoEvent;
  preview: PhotoAsset[];
  onOpenPhoto: (id: string) => void;
}) {
  const [name, setName] = useState(() => eventTitle(event));
  const [busy, setBusy] = useState(false);

  const answer = async (status: "confirmed" | "dismissed") => {
    setBusy(true);
    try {
      await photosApi.updateEvent(event.id, status === "confirmed" ? { status, title: name.trim() } : { status });
      if (status === "confirmed") showToast(t("photos.eventKept"));
      else {
        showToast(t("photos.eventDismissed"), () => {
          photosApi.updateEvent(event.id, { status: "suggested" }).then(notifyPhotosChanged, (error) => {
            showToast(apiErrorMessage(error, "photos.actionFailed"));
          });
        });
      }
      notifyPhotosChanged();
    } catch (error) {
      showToast(apiErrorMessage(error, "photos.actionFailed"));
    } finally {
      setBusy(false);
    }
  };

  return (
    <ChapterShell date={formatRange(event.startAt, event.endAt)} note={t("photos.newSuggestion")} dot="bg-brand">
      <section aria-label={t("photos.suggestedEvent")} className="flex flex-wrap overflow-hidden rounded-xl bg-card">
        <div className="grid min-h-64 flex-[1.3_1_320px] auto-rows-fr grid-cols-2 gap-[3px]">
          {preview.slice(0, 4).map((asset) => (
            <CoverCard
              key={asset.id}
              asset={asset}
              label={t("photos.openPhoto", { date: formatShortDay(asset.takenAt) })}
              onClick={() => onOpenPhoto(asset.id)}
              className="min-h-32"
            />
          ))}
        </div>
        <form
          className="flex flex-[1_1_300px] flex-col justify-center gap-3.5 p-5 md:p-7"
          onSubmit={(submit) => {
            submit.preventDefault();
            void answer("confirmed");
          }}
        >
          <div>
            <h3 className="mb-1.5 text-xl leading-tight font-semibold text-white">{t("photos.belongsTogether")}</h3>
            <p className="text-sm text-zinc-400">
              {[countLabel(event.count), event.places.join(", ")].filter(Boolean).join(" · ")}
            </p>
            <Link href={`/photos/event/${event.id}`} className="flex min-h-11 items-center text-sm underline underline-offset-4">
              {t("photos.viewAll")}
            </Link>
          </div>
          <label className="flex flex-col gap-1.5 text-xs text-zinc-400">
            {t("photos.eventName")}
            <input
              value={name}
              onChange={(change) => setName(change.target.value)}
              className="min-h-11 w-full rounded-lg border border-white/20 bg-black px-3 text-base text-white"
            />
          </label>
          <div className="flex flex-wrap gap-2">
            <ActionButton type="submit" tone="primary" disabled={busy || !name.trim()}>
              <Check />
              {t("photos.keepEvent")}
            </ActionButton>
            <ActionButton tone="outline" disabled={busy} onClick={() => void answer("dismissed")}>
              {t("photos.noEvent")}
            </ActionButton>
          </div>
        </form>
      </section>
    </ChapterShell>
  );
}
