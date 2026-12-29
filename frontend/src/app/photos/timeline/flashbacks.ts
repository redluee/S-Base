import type { PhotoFlashback } from "@backend/types/photos";
import { t } from "@/lib/lang";
import { formatShortDay } from "../shared/format";
import type { Story } from "../stories/story-machine";

export function flashbackStory(flashback: PhotoFlashback): Story {
  const title = t(flashback.yearsAgo === 1 ? "photos.yearAgo" : "photos.yearsAgo", { count: String(flashback.yearsAgo) });
  const eventId = flashback.assets.find((asset) => asset.eventId)?.eventId;
  const detail = flashback.title ?? flashback.assets.find((asset) => asset.place)?.place?.name;
  return {
    id: flashback.id,
    title,
    subtitle: [formatShortDay(flashback.date), detail].filter(Boolean).join(", "),
    assets: flashback.assets,
    href: eventId ? `/photos/event/${eventId}` : undefined,
  };
}
