"use client";

import { Upload } from "lucide-react";
import { useEffect, useState, useSyncExternalStore } from "react";
import { t } from "@/lib/lang";
import { useMounted } from "../shared/overlay-hooks";
import { fromDrop } from "./collect-files";
import { UploadDialog } from "./upload-dialog";
import { addUploads, idleUploads, openUpload, subscribeUploads, uploadDialog, uploadSnapshot } from "./upload-store";

const CLOSED = { open: false } as const;
const hasFiles = (event: DragEvent) => event.dataTransfer?.types.includes("Files") ?? false;

function useDropAnywhere() {
  const [over, setOver] = useState(false);
  useEffect(() => {
    let depth = 0;
    const enter = (event: DragEvent) => {
      if (!hasFiles(event)) return;
      depth += 1;
      setOver(true);
    };
    const leave = (event: DragEvent) => {
      if (!hasFiles(event)) return;
      depth = Math.max(0, depth - 1);
      if (depth === 0) setOver(false);
    };
    const move = (event: DragEvent) => {
      if (hasFiles(event)) event.preventDefault();
    };
    const drop = (event: DragEvent) => {
      if (!hasFiles(event) || !event.dataTransfer) return;
      event.preventDefault();
      depth = 0;
      setOver(false);
      void fromDrop(event.dataTransfer).then((files) => addUploads(files));
    };
    const events = [["dragenter", enter], ["dragleave", leave], ["dragover", move], ["drop", drop]] as const;
    for (const [name, handler] of events) window.addEventListener(name, handler);
    return () => {
      for (const [name, handler] of events) window.removeEventListener(name, handler);
    };
  }, []);
  return over;
}

export function UploadHost() {
  return useMounted() ? <Host /> : null;
}

function Host() {
  const uploads = useSyncExternalStore(subscribeUploads, uploadSnapshot, idleUploads);
  const dialog = useSyncExternalStore(uploadDialog.subscribe, uploadDialog.get, () => CLOSED);
  const over = useDropAnywhere();
  const percent = uploads.totalBytes ? Math.floor((uploads.sentBytes / uploads.totalBytes) * 100) : 0;

  return (
    <>
      {dialog.open && <UploadDialog uploads={uploads} eventId={dialog.eventId} />}
      {!dialog.open && uploads.pending + uploads.failed > 0 && (
        <button
          type="button"
          onClick={() => openUpload()}
          className="stick-bottom fixed right-4 bottom-[calc(1rem+env(safe-area-inset-bottom))] z-30 flex min-h-12 cursor-pointer items-center gap-2 rounded-full bg-popover px-4 text-sm font-medium text-white ring-1 ring-white/20"
        >
          <Upload className="size-4 text-brand" />
          {uploads.pending > 0
            ? t(uploads.online ? "photos.uploadingProgress" : "photos.uploadPaused", { count: String(uploads.pending), percent: String(percent) })
            : t("photos.uploadErrors", { count: String(uploads.failed) })}
        </button>
      )}
      {over && (
        <div className="pointer-events-none fixed inset-3 z-[95] grid place-items-center rounded-2xl border-2 border-dashed border-brand bg-black/85 text-lg font-semibold text-white">
          {t("photos.dropNow")}
        </div>
      )}
    </>
  );
}
