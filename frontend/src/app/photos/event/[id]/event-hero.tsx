"use client";

import { useState } from "react";
import type { PhotoEvent } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { CoverImage } from "../../shared/cover";
import { formatRange } from "../../shared/format";
import { eventTitle } from "../../shared/titles";
import { showToast } from "../../shared/toast";

export function EventHero({ event, onSaved }: { event: PhotoEvent; onSaved: (event: PhotoEvent) => void }) {
  const [draft, setDraft] = useState<string | null>(null);

  const save = async () => {
    const title = draft?.trim();
    setDraft(null);
    if (!title || title === eventTitle(event)) return;
    onSaved({ ...event, title });
    try {
      onSaved(await photosApi.updateEvent(event.id, { title }));
    } catch (error) {
      onSaved(event);
      showToast(apiErrorMessage(error, "photos.actionFailed"));
    }
  };

  return (
    <section data-theme="dark" className="relative mb-4 flex min-h-[clamp(340px,42vw,540px)] items-end overflow-hidden rounded-2xl text-white">
      <CoverImage asset={event.cover} large />
      <span className="absolute inset-x-0 top-1/3 bottom-0 bg-gradient-to-t from-black/90 to-transparent" />
      <div className="relative w-full p-4 md:p-9">
        <p className="text-sm text-zinc-200">{formatRange(event.startAt, event.endAt)}</p>
        <h1>
          <input
            aria-label={t("photos.eventName")}
            value={draft ?? eventTitle(event)}
            maxLength={120}
            onChange={(change) => setDraft(change.target.value)}
            onBlur={() => void save()}
            onKeyDown={(key) => key.key === "Enter" && key.currentTarget.blur()}
            className="large-field my-1 block w-full border-0 border-b border-dashed border-white/45 bg-transparent py-1.5 font-display text-3xl leading-tight text-white md:text-5xl"
          />
        </h1>
        <p className="text-[0.95rem] text-zinc-200">{event.places.join(", ")}</p>
      </div>
    </section>
  );
}
