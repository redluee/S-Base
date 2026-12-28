"use client";

import { MapPin, X } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import type { PhotoAsset, PhotoDetail } from "@backend/types/photos";
import { apiErrorMessage } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { PlacePicker } from "../map/place-picker";
import { formatBytes } from "../shared/format";
import { ActionButton, IconButton } from "../shared/icon-button";
import { showToast } from "../shared/toast";
import { DetailsDate } from "./details-date";
import { DetailsFaces } from "./details-faces";
import { useDetail } from "./use-detail";

export function DetailsPanel({
  assetId,
  onChange,
  onClose,
}: {
  assetId: string;
  onChange: (patch: Partial<PhotoAsset> & { id: string }) => void;
  onClose: () => void;
}) {
  const { detail, setDetail, error, reload } = useDetail(assetId);
  const [picking, setPicking] = useState(false);

  const apply = (next: PhotoDetail) => {
    setDetail(next);
    onChange({ id: next.id, takenAt: next.takenAt, place: next.place, eventId: next.eventId });
  };
  const setPlace = async (placeId: string | null) => {
    setPicking(false);
    try {
      await photosApi.bulk([assetId], { action: "setPlace", placeId });
      apply(await photosApi.asset(assetId));
    } catch (reason) {
      showToast(apiErrorMessage(reason, "photos.actionFailed"));
    }
  };

  return (
    <aside
      aria-label={t("photos.details")}
      className="flex max-h-[55dvh] w-full shrink-0 flex-col gap-5 overflow-y-auto border-t border-white/10 bg-black px-4 pt-3 pb-[calc(1.5rem+env(safe-area-inset-bottom))] lg:max-h-none lg:w-80 lg:border-t-0 lg:border-l lg:px-5"
    >
      <div className="flex justify-end lg:hidden">
        <IconButton label={t("photos.close")} onClick={onClose}>
          <X className="size-5" />
        </IconButton>
      </div>
      {error && <p className="text-sm text-destructive">{error}</p>}
      {!detail && !error && <p className="text-sm text-zinc-400">{t("photos.loading")}</p>}
      {detail && (
        <>
          <DetailsDate key={detail.id} detail={detail} onSaved={apply} />
          <section>
            <h3 className="mb-1.5 text-sm font-semibold text-white">{t("photos.place")}</h3>
            <p className="mb-2 text-sm text-zinc-300">{detail.place?.name ?? t("photos.noPlaceYet")}</p>
            <ActionButton onClick={() => setPicking(true)}>
              <MapPin />
              {t(detail.place ? "photos.changePlace" : "photos.addPlace")}
            </ActionButton>
          </section>
          <DetailsFaces key={`faces-${detail.id}`} detail={detail} onChanged={() => void reload()} />
          {detail.event && (
            <section>
              <h3 className="mb-1 text-sm font-semibold text-white">{t("photos.event")}</h3>
              <Link href={`/photos/event/${detail.event.id}`} className="flex min-h-11 items-center text-sm underline underline-offset-4">
                {detail.event.title || t("photos.viewEvent")}
              </Link>
            </section>
          )}
          {detail.labels.length > 0 && (
            <section>
              <h3 className="mb-2 text-sm font-semibold text-white">{t("photos.recognised")}</h3>
              <ul className="flex flex-wrap gap-1.5">
                {detail.labels.map((label) => (
                  <li key={label.nl}>
                    <Link href={`/photos/search?q=${encodeURIComponent(label.nl)}`} className="flex min-h-11 items-center rounded-full bg-secondary px-3.5 text-sm">
                      {label.nl}
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          )}
          <section className="text-xs leading-relaxed break-all text-zinc-400">
            <p>{detail.name}</p>
            <p>{[detail.camera, `${detail.width} × ${detail.height}`, formatBytes(detail.size)].filter(Boolean).join(" · ")}</p>
            {detail.guestName && <p>{t("photos.addedBy", { name: detail.guestName })}</p>}
          </section>
        </>
      )}
      {picking && <PlacePicker onClose={() => setPicking(false)} onPick={(placeId) => void setPlace(placeId)} />}
    </aside>
  );
}
