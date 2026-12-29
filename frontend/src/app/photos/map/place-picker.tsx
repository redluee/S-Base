"use client";

import { useEffect, useState } from "react";
import type { PhotoPlace } from "@backend/types/photos";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { SheetDialog } from "../shared/sheet-dialog";
import { placeChoices } from "./place-choices";

export function PlacePicker({ onPick, onClose }: { onPick: (placeId: string | null) => void; onClose: () => void }) {
  const [query, setQuery] = useState("");
  const [found, setFound] = useState<{ places: PhotoPlace[]; text: string }>({ places: [], text: "" });
  const [busy, setBusy] = useState(false);
  const { error, report, clear } = useActionError();

  useEffect(() => {
    let stale = false;
    const text = query.trim();
    const timer = setTimeout(
      async () => {
        try {
          const places = text ? await photosApi.searchPlaces(text) : await photosApi.places();
          if (!stale) setFound({ places, text });
        } catch (err) {
          if (!stale) report(err, "photos.places.loadFailed");
        }
      },
      text ? 200 : 0,
    );
    return () => {
      stale = true;
      clearTimeout(timer);
    };
  }, [query, report]);

  const pick = async (place: PhotoPlace) => {
    if (busy) return;
    if (place.id) return onPick(place.id);
    setBusy(true);
    clear();
    try {
      const created = await photosApi.createPlace({
        name: place.name,
        country: place.country ?? undefined,
        lat: place.lat ?? undefined,
        lon: place.lon ?? undefined,
        custom: place.custom,
      });
      onPick(created.id);
    } catch (err) {
      report(err, "photos.places.saveFailed");
    } finally {
      setBusy(false);
    }
  };

  const choices = placeChoices(found.places, query, found.text);

  return (
    <SheetDialog title={t("photos.places.title")} onClose={onClose}>
      <div className="flex flex-col gap-4">
      <Label className="flex flex-col items-start gap-2 text-muted-foreground">
        {t("photos.places.search")}
        <Input value={query} onChange={(event) => setQuery(event.target.value)} autoFocus maxLength={100} className="h-12 text-base text-foreground" />
      </Label>
      <InlineAlert>{error}</InlineAlert>
      <ul className="flex max-h-[45dvh] flex-col overflow-y-auto">
        {choices.map((place) => (
          <li key={place.id ?? `${place.custom}-${place.name}-${place.lat}-${place.lon}`} className="border-t border-border">
            <button type="button" disabled={busy} onClick={() => pick(place)} className="flex min-h-13 w-full flex-col justify-center py-2 text-left hover:bg-white/5 disabled:opacity-50">
              <span className="text-sm font-medium">{place.name}</span>
              <span className="text-xs text-muted-foreground">
                {place.custom && !place.id ? t("photos.places.saveOwn") : [place.custom ? t("photos.places.own") : place.country, place.count > 0 ? t("photos.places.count", { count: String(place.count) }) : null].filter(Boolean).join(" · ")}
              </span>
            </button>
          </li>
        ))}
      </ul>
      <Button variant="ghost" className="min-h-11 self-start text-muted-foreground hover:bg-white/10" onClick={() => onPick(null)}>
        {t("photos.places.clear")}
      </Button>
      </div>
    </SheetDialog>
  );
}
