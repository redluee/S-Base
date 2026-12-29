"use client";

import Link from "next/link";
import { useState, useSyncExternalStore } from "react";
import type { PhotoEvent, PhotoShare } from "@backend/types/photos";
import { Button, buttonVariants } from "@/components/ui/button";
import { copyText } from "@/lib/clipboard";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { eventTitle } from "../shared/titles";
import { QrCode } from "./qr-code";
import { shareMessage, shareUrl, whatsappUrl } from "./share-text";

export function ShareLink({ event, share, origin }: { event: PhotoEvent; share: PhotoShare; origin: string }) {
  const [copied, setCopied] = useState<boolean | null>(null);
  const canShare = useSyncExternalStore(() => () => {}, () => typeof navigator.share === "function", () => false);
  const url = shareUrl(origin, share.token);
  const title = eventTitle(event);
  const message = shareMessage(title, url, share.allowUpload);

  return (
    <div className="flex flex-col items-center gap-4 sm:flex-row sm:items-start">
      <figure className="flex shrink-0 flex-col items-center gap-2">
        <QrCode value={url} label={t("photos.share.qrLabel")} className="size-44 rounded-xl" />
        <figcaption className="text-xs text-muted-foreground">{t("photos.share.scan")}</figcaption>
      </figure>
      <div className="flex w-full min-w-0 flex-col gap-2">
        <p className="rounded-lg bg-secondary px-3 py-2 text-sm break-all select-all">{url}</p>
        <a href={whatsappUrl(message)} target="_blank" rel="noreferrer" className={cn(buttonVariants(), "min-h-11 bg-brand text-zinc-950 hover:bg-brand-hover")}>
          {t("photos.share.whatsapp")}
        </a>
        <Button variant="secondary" className="min-h-11" onClick={async () => setCopied(await copyText(url))}>
          {t(copied ? "photos.share.copied" : "photos.share.copy")}
        </Button>
        {copied === false && <p role="alert" className="text-sm text-destructive">{t("photos.share.copyFailed")}</p>}
        {canShare && (
          <Button variant="outline" className="min-h-11" onClick={() => navigator.share({ title, text: message }).catch(() => {})}>
            {t("photos.share.native")}
          </Button>
        )}
        {share.expiresAt && (
          <p className="text-xs text-muted-foreground">
            {t("photos.share.expiresOn", { date: new Date(share.expiresAt).toLocaleDateString("nl-NL", { day: "numeric", month: "long" }) })}
          </p>
        )}
        <Link href={`/m/${share.token}`} target="_blank" className="flex min-h-11 items-center text-sm underline underline-offset-4">
          {t("photos.share.preview")}
        </Link>
      </div>
    </div>
  );
}
