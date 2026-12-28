"use client";

import { Upload } from "lucide-react";
import { useEffect, useRef, useState, useSyncExternalStore } from "react";
import { fromFileList } from "@/app/photos/upload/collect-files";
import { UPLOAD_ACCEPT } from "@/app/photos/upload/upload-dialog";
import { UploadEngine } from "@/app/photos/upload/upload-engine";
import { UploadList } from "@/app/photos/upload/upload-list";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { photosApi } from "@/lib/api/photos";
import { t } from "@/lib/lang";
import { GUEST_NAME_MAX, readGuestName, useGuestName } from "./guest-name";
import { guestTransport } from "./guest-transport";

export function GuestUpload({ token, owner, onUploaded }: { token: string; owner: string; onUploaded: () => void }) {
  const [name, setName] = useGuestName();
  const [asked, setAsked] = useState(false);
  const [engine] = useState(() => new UploadEngine(guestTransport(photosApi, token, readGuestName), { concurrency: 2 }));
  const uploads = useSyncExternalStore(engine.subscribe, engine.getSnapshot, engine.getSnapshot);
  const input = useRef<HTMLInputElement>(null);
  const field = useRef<HTMLInputElement>(null);
  const arrived = uploads.done + uploads.duplicates;
  const busy = uploads.pending > 0;

  useEffect(() => {
    if (arrived === 0) return;
    const timer = setTimeout(onUploaded, 1500);
    return () => clearTimeout(timer);
  }, [arrived, onUploaded]);

  useEffect(() => {
    const connection = () => engine.setOnline(navigator.onLine);
    window.addEventListener("online", connection);
    window.addEventListener("offline", connection);
    return () => {
      window.removeEventListener("online", connection);
      window.removeEventListener("offline", connection);
    };
  }, [engine]);

  useEffect(() => {
    if (!busy) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [busy]);

  const choose = () => {
    if (name.trim()) return input.current?.click();
    setAsked(true);
    field.current?.focus();
  };

  return (
    <section className="mx-4 flex flex-col gap-3 rounded-2xl bg-card p-5">
      <h2 className="text-lg font-semibold">{t("photos.guest.wereYouThere")}</h2>
      <Label className="flex flex-col items-start gap-1.5 text-muted-foreground">
        {t("photos.guest.name")}
        <Input ref={field} value={name} onChange={(event) => setName(event.target.value)} placeholder={t("photos.guest.namePlaceholder")} maxLength={GUEST_NAME_MAX} autoComplete="given-name" className="h-12 text-base text-foreground" />
      </Label>
      <Button onClick={choose} className="min-h-12 bg-brand text-zinc-950 hover:bg-brand-hover">
        <Upload />
        {t("photos.guest.add")}
      </Button>
      <input
        ref={input}
        type="file"
        multiple
        hidden
        accept={UPLOAD_ACCEPT}
        onChange={(event) => {
          if (event.currentTarget.files) engine.add(fromFileList(event.currentTarget.files));
          event.currentTarget.value = "";
        }}
      />
      <p role="status" className="text-sm text-pretty text-muted-foreground">
        {asked && !name.trim()
          ? t("photos.guest.nameFirst", { owner })
          : uploads.items.length === 0
            ? t("photos.guest.noAccount")
            : !uploads.online
              ? t("photos.guest.offline")
              : busy
                ? t("photos.guest.busy", { done: String(arrived), total: String(arrived + uploads.pending) })
                : uploads.failed > 0
                  ? t("photos.guest.partly", { done: String(arrived), failed: String(uploads.failed) })
                  : t("photos.guest.thanks", { name: name.trim() })}
      </p>
      {uploads.items.length > 0 && (
        <div className="max-h-64 overflow-y-auto">
          <UploadList items={uploads.items} onCancel={(key) => engine.cancel(key)} />
        </div>
      )}
      {!busy && uploads.items.some((item) => item.state === "error") && (
        <Button variant="secondary" className="min-h-11" onClick={() => engine.retryFailed()}>
          {t("photos.guest.retry")}
        </Button>
      )}
    </section>
  );
}
