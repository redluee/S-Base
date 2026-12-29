"use client";

import Link from "next/link";
import type { PhotoMapPlace } from "@backend/types/photos";
import { InlineAlert } from "@/components/ui/inline-alert";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { AssetBrowser } from "../search/asset-browser";
import { usePhotoPages } from "../shared/use-photo-pages";

const PREVIEW = 8;

export function PlaceStrip({ place }: { place: PhotoMapPlace }) {
  const pages = usePhotoPages(() => photosApi.assets({ placeId: place.id, limit: PREVIEW }));
  return (
    <section aria-label={place.name} className="flex flex-col gap-2">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-semibold">{place.name}</h2>
        <Link href={`/photos/map/${place.id}`} className="flex min-h-11 items-center text-sm underline underline-offset-4">
          {t(place.count === 1 ? "photos.map.allOne" : "photos.map.all", { count: String(place.count) })}
        </Link>
      </div>
      <InlineAlert>{pages.error}</InlineAlert>
      <AssetBrowser pages={{ ...pages, hasMore: false, loadMore: undefined }} />
    </section>
  );
}
