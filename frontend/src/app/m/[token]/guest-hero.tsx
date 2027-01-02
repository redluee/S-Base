import Image from "next/image";
import type { PhotoGuestEvent } from "@backend/types/photos";
import { formatRange } from "@/app/photos/shared/format";
import { eventTitle } from "@/app/photos/shared/titles";
import { guestFileUrl } from "@/lib/api/photos";
import { t } from "@/lib/lang";

export function GuestHero({ token, event }: { token: string; event: PhotoGuestEvent }) {
  return (
    <header data-theme="dark" className="relative flex min-h-64 flex-col justify-end overflow-hidden bg-black text-white sm:min-h-96 sm:rounded-b-2xl">
      {event.cover?.status === "ready" && <Image src={guestFileUrl(token, event.cover.id, "screen")} alt="" fill unoptimized priority className="object-cover" />}
      <span aria-hidden="true" className="absolute inset-x-0 bottom-0 h-3/4 bg-linear-to-t from-black to-transparent" />
      <div className="relative flex flex-col gap-1 px-5 pt-16 pb-3">
        <p className="text-sm">{t("photos.guest.sharedBy", { owner: event.owner })}</p>
        <h1 className="font-display text-4xl text-balance break-words">{eventTitle({ ...event, places: [] })}</h1>
        <p className="text-sm text-zinc-200">
          {formatRange(event.startAt, event.endAt)} · {t(event.count === 1 ? "photos.countOne" : "photos.countMany", { count: String(event.count) })}
        </p>
      </div>
    </header>
  );
}
