"use client";

import type { PhotoEvent } from "@backend/types/photos";
import { t } from "@/lib/lang";
import { formatRange } from "./format";
import { eventTitle } from "./titles";
import { useEventOptions } from "./use-event-options";

export function EventList({ exclude, onPick }: { exclude?: string; onPick: (event: PhotoEvent) => void }) {
  const { events, error } = useEventOptions();
  if (error) return <p className="text-sm text-destructive">{error}</p>;
  if (!events) return <p className="py-3 text-sm text-zinc-400">{t("photos.loading")}</p>;
  const options = events.filter((event) => event.id !== exclude);
  if (options.length === 0) return <p className="py-3 text-sm text-zinc-400">{t("photos.noEvents")}</p>;
  return (
    <ul>
      {options.map((event) => (
        <li key={event.id} className="border-t border-white/10">
          <button
            type="button"
            onClick={() => onPick(event)}
            className="flex min-h-14 w-full cursor-pointer flex-col justify-center gap-0.5 py-2 text-left hover:bg-white/5"
          >
            <span className="text-sm font-medium text-white">{eventTitle(event)}</span>
            <span className="text-xs text-zinc-400">{formatRange(event.startAt, event.endAt)}</span>
          </button>
        </li>
      ))}
    </ul>
  );
}
