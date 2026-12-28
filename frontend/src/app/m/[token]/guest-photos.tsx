"use client";

import { useMemo, useState } from "react";
import type { PhotoVariant } from "@backend/shared/photos";
import { PhotoGrid } from "@/app/photos/shared/photo-grid";
import { PhotoViewer } from "@/app/photos/viewer/photo-viewer";
import { guestFileUrl } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import type { GuestPages } from "./use-guest-assets";

export function GuestPhotos({ token, allowDownload, pages }: { token: string; allowDownload: boolean; pages: GuestPages }) {
  const [openId, setOpenId] = useState<string | null>(null);
  const guest = useMemo(
    () => ({ fileUrl: (id: string, variant: PhotoVariant, download?: boolean) => guestFileUrl(token, id, variant, download), allowDownload }),
    [token, allowDownload],
  );
  return (
    <section className="px-1 sm:px-4">
      {pages.error && <p role="alert" className="px-3 py-2 text-sm text-destructive">{pages.error}</p>}
      {pages.loaded && pages.assets.length === 0 && <p className="px-3 py-6 text-center text-sm text-muted-foreground">{t("photos.guest.empty")}</p>}
      <PhotoGrid assets={pages.assets} onOpen={setOpenId} hasMore={pages.hasMore} onLoadMore={pages.loadMore} fileUrl={guest.fileUrl} />
      <PhotoViewer assets={pages.assets} openId={openId} onClose={() => setOpenId(null)} onNavigate={setOpenId} onChange={() => {}} hasMore={pages.hasMore} onLoadMore={pages.loadMore} guest={guest} />
    </section>
  );
}
