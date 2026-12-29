"use client";

import { FolderUp, Upload } from "lucide-react";
import Link from "next/link";
import { useRef } from "react";
import { t } from "@/lib/lang";
import { formatBytes } from "../shared/format";
import { ActionButton } from "../shared/icon-button";
import { SheetDialog } from "../shared/sheet-dialog";
import { fromFileList } from "./collect-files";
import type { UploadSnapshot } from "./upload-types";
import { UploadList } from "./upload-list";
import { addUploads, closeUpload, uploadEngine } from "./upload-store";

/** Explicit HEIC and MOV types make iPhone Safari hand over the originals instead of converted copies. */
export const UPLOAD_ACCEPT = "image/*,video/*,image/heic,image/heif,.heic,.heif,.mov,.dng";

export function UploadDialog({ uploads, eventId }: { uploads: UploadSnapshot; eventId?: string }) {
  const files = useRef<HTMLInputElement>(null);
  const folder = useRef<HTMLInputElement>(null);
  const pick = (input: HTMLInputElement) => {
    if (input.files) addUploads(fromFileList(input.files), eventId);
    input.value = "";
  };

  return (
    <SheetDialog title={t("photos.uploadTitle")} onClose={closeUpload}>
      <div className="mb-3 rounded-xl border border-dashed border-white/35 px-4 py-6 text-center">
        <p className="mb-1.5 text-base font-semibold text-white">{t("photos.dropHint")}</p>
        <p className="mb-4 text-sm text-zinc-400">{t("photos.uploadExplanation")}</p>
        <div className="flex flex-wrap justify-center gap-2">
          <ActionButton tone="primary" onClick={() => files.current?.click()}>
            <Upload />
            {t("photos.chooseFiles")}
          </ActionButton>
          <ActionButton onClick={() => folder.current?.click()} className="pointer-coarse:hidden">
            <FolderUp />
            {t("photos.chooseFolder")}
          </ActionButton>
        </div>
        <input ref={files} type="file" multiple accept={UPLOAD_ACCEPT} hidden onChange={(event) => pick(event.currentTarget)} />
        <input
          ref={(node) => {
            folder.current = node;
            node?.setAttribute("webkitdirectory", "");
          }}
          type="file"
          multiple
          hidden
          onChange={(event) => pick(event.currentTarget)}
        />
      </div>
      {uploads.items.length > 0 && (
        <>
          <div aria-live="polite" className="mb-2 text-sm text-zinc-300">
            {!uploads.online && <p className="text-destructive">{t("photos.offline")}</p>}
            <p>
              {t("photos.uploadSummary", {
                done: String(uploads.done),
                pending: String(uploads.pending),
                duplicates: String(uploads.duplicates),
                failed: String(uploads.failed),
              })}
            </p>
            {uploads.pending > 0 && (
              <p className="text-zinc-400">{`${formatBytes(uploads.sentBytes)} / ${formatBytes(uploads.totalBytes)}`}</p>
            )}
          </div>
          <div className="mb-2 flex flex-wrap gap-2">
            {uploads.items.some((item) => item.state === "error") && (
              <ActionButton tone="outline" onClick={() => uploadEngine().retryFailed()}>
                {t("photos.retry")}
              </ActionButton>
            )}
            {uploads.pending > 0 ? (
              <ActionButton tone="outline" onClick={() => uploadEngine().cancelAll()}>
                {t("photos.cancelAll")}
              </ActionButton>
            ) : (
              <ActionButton tone="outline" onClick={() => uploadEngine().clearFinished()}>
                {t("photos.clearList")}
              </ActionButton>
            )}
          </div>
          <UploadList items={uploads.items} onCancel={(key) => uploadEngine().cancel(key)} />
        </>
      )}
      <Link href="/photos/devices" onClick={closeUpload} className="flex min-h-11 items-center text-sm underline underline-offset-4">
        {t("photos.androidLink")}
      </Link>
    </SheetDialog>
  );
}
