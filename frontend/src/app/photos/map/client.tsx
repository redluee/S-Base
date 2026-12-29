"use client";

import { MapPinOff } from "lucide-react";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import type { PhotoMapPlace } from "@backend/types/photos";
import { ActionErrorScope } from "@/components/ui/action-error";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useServerState } from "@/lib/use-server-state";
import { useActionError } from "@/lib/use-action-error";
import { onPhotosChanged } from "../shared/photos-bus";
import { PlaceStrip } from "./place-strip";
import { WorldMap } from "./world-map";
import { PageTitle } from "../shared/states";

export function MapClient({ initial }: { initial: PhotoMapPlace[] | null }) {
  const [places, setPlaces] = useServerState(initial);
  const [group, setGroup] = useState<string[]>([]);
  const [placeId, setPlaceId] = useState<string | null>(null);
  const actionError = useActionError();
  const { report } = actionError;

  const load = useCallback(async () => {
    try {
      setPlaces(await photosApi.places());
    } catch (err) {
      report(err, "photos.places.loadFailed");
    }
  }, [report, setPlaces]);

  useEffect(() => {
    if (!initial) void Promise.resolve().then(load);
    return onPhotosChanged(() => void load());
  }, [initial, load]);

  const used = (places ?? []).filter((place) => place.count > 0);
  const unmapped = used.filter((place) => place.lat === null || place.lon === null);
  const inGroup = used.filter((place) => group.includes(place.id)).sort((a, b) => b.count - a.count);
  const selected = used.find((place) => place.id === placeId) ?? null;

  const select = (ids: string[]) => {
    setGroup(ids);
    const biggest = used.filter((place) => ids.includes(place.id)).sort((a, b) => b.count - a.count)[0];
    setPlaceId(biggest?.id ?? null);
  };

  return (
    <ActionErrorScope state={actionError} className="flex flex-col gap-4 py-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <PageTitle>{t("photos.map")}</PageTitle>
        <Link href="/photos/map/without" className="flex min-h-11 items-center gap-2 rounded-lg border border-border px-4 text-sm font-medium hover:bg-white/10">
          <MapPinOff className="size-4" />
          {t("photos.map.without")}
        </Link>
      </div>
      {places && used.length === 0 && <p className="max-w-prose text-sm text-pretty text-muted-foreground">{t("photos.map.empty")}</p>}
      <WorldMap places={used} selected={placeId} onSelect={select} />
      {inGroup.length > 1 && (
        <ul aria-label={t("photos.map.placesHere")} className="flex flex-wrap gap-2">
          {inGroup.map((place) => (
            <li key={place.id}>
              <button type="button" aria-pressed={place.id === placeId} onClick={() => setPlaceId(place.id)} className="min-h-11 rounded-full border border-border px-4 text-sm aria-pressed:bg-secondary">
                {place.name} · {place.count}
              </button>
            </li>
          ))}
        </ul>
      )}
      {selected && <PlaceStrip key={selected.id} place={selected} />}
      {unmapped.length > 0 && (
        <section className="flex flex-col gap-2">
          <h2 className="text-base font-semibold">{t("photos.map.unmapped")}</h2>
          <ul className="flex flex-wrap gap-2">
            {unmapped.map((place) => (
              <li key={place.id}>
                <Link href={`/photos/map/${place.id}`} className="flex min-h-11 items-center rounded-full border border-border px-4 text-sm hover:bg-white/10">
                  {place.name} · {place.count}
                </Link>
              </li>
            ))}
          </ul>
        </section>
      )}
    </ActionErrorScope>
  );
}
