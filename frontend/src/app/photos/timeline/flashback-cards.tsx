"use client";

import { useEffect, useState } from "react";
import type { PhotoFlashback } from "@backend/types/photos";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { StoryPlayer } from "../stories/story-player";
import { CoverCard } from "../shared/cover";
import { formatDayMonth, localDate } from "../shared/format";
import { onPhotosChanged } from "../shared/photos-bus";
import { flashbackStory } from "./flashbacks";

export function FlashbackCards() {
  const [flashbacks, setFlashbacks] = useState<PhotoFlashback[]>([]);
  const [openIndex, setOpenIndex] = useState<number | null>(null);
  const [today, setToday] = useState("");

  useEffect(() => {
    const load = () => {
      const date = localDate();
      // A failed flashback request only hides this strip; the timeline below reports its own errors.
      photosApi.flashbacks(date).then(
        (value) => {
          setToday(date);
          setFlashbacks(value.filter((flashback) => flashback.assets.length > 0));
        },
        () => setFlashbacks([]),
      );
    };
    load();
    return onPhotosChanged(load);
  }, []);

  if (flashbacks.length === 0) return null;
  const stories = flashbacks.map(flashbackStory);

  return (
    <section aria-label={t("photos.flashbacks")} className="mb-9 md:mb-12">
      <h2 className="mb-3 text-base font-semibold text-white">{t("photos.flashbacksOf", { date: formatDayMonth(today) })}</h2>
      <div className="flex snap-x snap-mandatory gap-2 overflow-x-auto [scrollbar-width:none]">
        {flashbacks.map((flashback, index) => (
          <CoverCard
            key={flashback.id}
            asset={flashback.assets[0]}
            large
            label={`${stories[index].title}, ${stories[index].subtitle}`}
            onClick={() => setOpenIndex(index)}
            className="h-[clamp(210px,23vw,290px)] flex-[1_0_min(270px,74vw)] snap-start rounded-xl"
          >
            <span className="absolute right-4 bottom-4 left-4 flex flex-col gap-1">
              <span className="text-xl font-semibold">{stories[index].title}</span>
              <span className="text-sm text-zinc-200">{stories[index].subtitle}</span>
            </span>
          </CoverCard>
        ))}
      </div>
      {openIndex !== null && (
        <StoryPlayer stories={stories} initialIndex={openIndex} onClose={() => setOpenIndex(null)} />
      )}
    </section>
  );
}
