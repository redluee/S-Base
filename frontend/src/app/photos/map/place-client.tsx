"use client";

import { ArrowLeft } from "lucide-react";
import Link from "next/link";
import { useEffect, useState } from "react";
import { InlineAlert } from "@/components/ui/inline-alert";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { AssetBrowser } from "../search/asset-browser";
import { usePhotoPages } from "../shared/use-photo-pages";
import { PageTitle } from "../shared/states";

export function PlaceClient({ id }: { id: string }) {
  const [name, setName] = useState("");
  const pages = usePhotoPages((cursor) => photosApi.assets({ placeId: id, cursor }));

  useEffect(() => {
    photosApi.places().then(
      (places) => setName(places.find((place) => place.id === id)?.name ?? ""),
      () => {},
    );
  }, [id]);

  return (
    <div className="flex flex-col gap-4 py-4">
      <Link href="/photos/map" className="flex min-h-11 items-center gap-2 self-start text-sm text-muted-foreground hover:text-foreground">
        <ArrowLeft className="size-4" />
        {t("photos.map.back")}
      </Link>
      <PageTitle>{name || t("photos.place")}</PageTitle>
      <InlineAlert>{pages.error}</InlineAlert>
      {!pages.loading && pages.assets.length === 0 && !pages.error && <p className="text-sm text-muted-foreground">{t("photos.map.noPhotos")}</p>}
      <AssetBrowser pages={pages} />
    </div>
  );
}
