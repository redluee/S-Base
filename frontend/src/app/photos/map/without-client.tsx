"use client";

import { ArrowLeft, MapPin } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import type { PhotoPage } from "@backend/types/photos";
import { ActionErrorScope } from "@/components/ui/action-error";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { AssetBrowser } from "../search/asset-browser";
import { bulkAll } from "../shared/bulk-api";
import { showToast } from "../shared/toast";
import { usePhotoPages } from "../shared/use-photo-pages";
import { useSelection } from "../shared/use-selection";
import { PlacePicker } from "./place-picker";
import { PageTitle } from "../shared/states";

export function WithoutPlaceClient({ initial }: { initial?: PhotoPage }) {
  const pages = usePhotoPages((cursor) => photosApi.assets({ noPlace: true, cursor }), initial);
  const selection = useSelection();
  const [picking, setPicking] = useState(false);
  const actionError = useActionError();
  const { report, clear } = actionError;

  const place = async (placeId: string | null) => {
    setPicking(false);
    if (!placeId) return;
    const ids = [...selection.ids];
    clear();
    try {
      await bulkAll(ids, { action: "setPlace", placeId });
      pages.remove(ids);
      selection.clear();
      showToast(t("photos.placeSaved"));
    } catch (err) {
      report(err, "photos.places.saveFailed");
    }
  };

  return (
    <ActionErrorScope state={actionError} className="flex flex-col gap-4 py-4">
      <Link href="/photos/map" className="flex min-h-11 items-center gap-2 self-start text-sm text-muted-foreground hover:text-foreground">
        <ArrowLeft className="size-4" />
        {t("photos.map.back")}
      </Link>
      <PageTitle>{t("photos.map.without")}</PageTitle>
      <p className="max-w-prose text-sm text-pretty text-muted-foreground">{t("photos.map.withoutHint")}</p>
      <InlineAlert>{pages.error}</InlineAlert>
      {pages.assets.length > 0 && (
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="secondary" className="min-h-11 px-4" onClick={() => selection.select(pages.assets.map((asset) => asset.id))}>
            {t("photos.map.selectShown", { count: String(pages.assets.length) })}
          </Button>
          <Button disabled={!selection.active} className="min-h-11 bg-brand px-4 text-zinc-950 hover:bg-brand-hover" onClick={() => setPicking(true)}>
            <MapPin />
            {t("photos.map.givePlace", { count: String(selection.count) })}
          </Button>
        </div>
      )}
      {!pages.loading && pages.assets.length === 0 && !pages.error && <p className="text-sm">{t("photos.map.allPlaced")}</p>}
      <AssetBrowser pages={pages} selection={selection} />
      {picking && <PlacePicker onClose={() => setPicking(false)} onPick={(placeId) => void place(placeId)} />}
    </ActionErrorScope>
  );
}
