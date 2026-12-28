"use client";

import { useEffect, useState, useSyncExternalStore } from "react";
import type { PhotoEvent, PhotoShare } from "@backend/types/photos";
import { useConfirm } from "@/components/ui/confirm-dialog";
import { Button } from "@/components/ui/button";
import { InlineAlert } from "@/components/ui/inline-alert";
import { Switch } from "@/components/ui/switch";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { useActionError } from "@/lib/use-action-error";
import { SheetDialog } from "../shared/sheet-dialog";
import { ShareLink } from "./share-link";

type Options = { allowUpload: boolean; allowDownload: boolean; expires: boolean };
const OPTIONS = ["allowUpload", "allowDownload", "expires"] as const;

export function ShareDialog({ event, onClose, onChange }: { event: PhotoEvent; onClose: () => void; onChange: (shared: boolean) => void }) {
  const [share, setShare] = useState<PhotoShare | null>();
  const [options, setOptions] = useState<Options>({ allowUpload: true, allowDownload: true, expires: true });
  const [busy, setBusy] = useState(false);
  const { error, report, clear } = useActionError();
  const { confirm, dialog } = useConfirm();
  const origin = useSyncExternalStore(() => () => {}, () => window.location.origin, () => "");

  useEffect(() => {
    photosApi
      .share(event.id)
      .then((found) => {
        setShare(found);
        if (found) setOptions({ allowUpload: found.allowUpload, allowDownload: found.allowDownload, expires: found.expiresAt !== null });
      })
      .catch((err) => report(err, "photos.share.loadFailed"));
  }, [event.id, report]);

  const run = async (action: () => Promise<PhotoShare | null>) => {
    setBusy(true);
    clear();
    try {
      const next = await action();
      setShare(next);
      onChange(next !== null);
    } catch (err) {
      report(err, "photos.share.saveFailed");
    } finally {
      setBusy(false);
    }
  };

  const toggle = (key: keyof Options) => {
    if (busy) return;
    const next = { ...options, [key]: !options[key] };
    setOptions(next);
    if (share) void run(() => photosApi.saveShare(event.id, next));
  };

  const stop = async () => {
    if (!(await confirm(t("photos.share.stopTitle"), { description: t("photos.share.stopHint"), confirmLabel: t("photos.share.stop") }))) return;
    await run(async () => {
      await photosApi.revokeShare(event.id);
      return null;
    });
  };

  const renew = async () => {
    if (!(await confirm(t("photos.share.renewTitle"), { description: t("photos.share.renewHint"), confirmLabel: t("photos.share.renew") }))) return;
    await run(() => photosApi.renewShare(event.id));
  };

  return (
    <SheetDialog title={t("photos.share.title")} onClose={onClose}>
      <div className="flex flex-col gap-4">
      <InlineAlert>{error}</InlineAlert>
      {share && origin && <ShareLink event={event} share={share} origin={origin} />}
      {share === null && <p className="text-sm text-pretty text-muted-foreground">{t("photos.share.intro")}</p>}
      <ul className="flex flex-col">
        {OPTIONS.map((key) => (
          <li key={key} className="flex min-h-12 items-center justify-between gap-4 border-t border-border text-sm">
            <span>{t(`photos.share.${key}`)}</span>
            <Switch checked={options[key]} onCheckedChange={() => toggle(key)} aria-label={t(`photos.share.${key}`)} />
          </li>
        ))}
      </ul>
      <p className="text-xs text-pretty text-muted-foreground">{t("photos.share.cloudflare")}</p>
      {share === null && (
        <Button disabled={busy} onClick={() => run(() => photosApi.saveShare(event.id, options))} className="min-h-12 bg-brand text-zinc-950 hover:bg-brand-hover">
          {t("photos.share.create")}
        </Button>
      )}
      {share && (
        <div className="flex flex-wrap justify-between gap-2">
          <Button variant="ghost" disabled={busy} onClick={renew} className="min-h-11 text-muted-foreground hover:bg-white/10">
            {t("photos.share.renew")}
          </Button>
          <Button variant="destructive" disabled={busy} onClick={stop} className="min-h-11 px-4">
            {t("photos.share.stop")}
          </Button>
        </div>
      )}
      {dialog}
      </div>
    </SheetDialog>
  );
}
