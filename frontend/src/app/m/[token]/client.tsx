"use client";

import { useCallback, useEffect, useState } from "react";
import type { PhotoGuestEvent } from "@backend/types/photos";
import { Button } from "@/components/ui/button";
import { apiErrorMessage, ApiError } from "@/lib/api/core";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { GuestHero } from "./guest-hero";
import { GuestPhotos } from "./guest-photos";
import { GuestUpload } from "./guest-upload";
import { useGuestAssets } from "./use-guest-assets";

type Load = { event: PhotoGuestEvent } | { expired: true } | { error: string } | null;

export function GuestClient({ token }: { token: string }) {
  const [state, setState] = useState<Load>(null);
  const pages = useGuestAssets(token);
  const { reload } = pages;

  const load = useCallback(async () => {
    try {
      setState({ event: await photosApi.guestEvent(token) });
    } catch (err) {
      setState(err instanceof ApiError && err.status === 404 ? { expired: true } : { error: apiErrorMessage(err, "photos.guest.loadFailed") });
    }
  }, [token]);

  useEffect(() => {
    void Promise.resolve().then(load);
  }, [load]);

  const refresh = useCallback(() => {
    void load();
    void reload();
  }, [load, reload]);

  if (!state || !("event" in state)) {
    return (
      <main id="main-content" className="mx-auto flex min-h-dvh w-full max-w-md flex-col items-center justify-center gap-4 px-6 text-center">
        {!state && <p role="status" className="text-sm text-muted-foreground">{t("photos.loading")}</p>}
        {state && "expired" in state && (
          <>
            <h1 className="font-display text-3xl text-balance">{t("photos.guest.expiredTitle")}</h1>
            <p className="text-sm text-pretty text-muted-foreground">{t("photos.guest.expired")}</p>
          </>
        )}
        {state && "error" in state && (
          <>
            <p role="alert" className="text-sm">{state.error}</p>
            <Button variant="secondary" className="min-h-11 px-5" onClick={refresh}>
              {t("photos.guest.retry")}
            </Button>
          </>
        )}
      </main>
    );
  }

  const { event } = state;
  return (
    <main id="main-content" className="mx-auto flex w-full max-w-5xl flex-col gap-4 pb-10">
      <GuestHero token={token} event={event} />
      {event.allowUpload && <GuestUpload token={token} owner={event.owner} onUploaded={refresh} />}
      <GuestPhotos token={token} allowDownload={event.allowDownload} pages={pages} />
    </main>
  );
}
