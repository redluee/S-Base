"use client";

import { CloudOff, Link2, Paperclip, X } from "lucide-react";
import type { Attachment } from "@backend/shared/notes";
import { t } from "@/lib/lang";

interface CaptureAttachmentsProps {
  photos: readonly Attachment[];
  pending: readonly File[];
  links: readonly Attachment[];
  onRemovePhoto: (url: string) => void;
  onRemovePending: (file: File) => void;
}

function RemoveButton({ onClick }: { onClick: () => void }) {
  return (
    <button
      type="button"
      aria-label={t("notes.capture.removeAttachment")}
      onClick={onClick}
      className="absolute -top-2 -right-2 grid size-11 place-items-center focus-visible:outline-2 focus-visible:outline-brand"
    >
      <X className="size-4 rounded-full bg-background" />
    </button>
  );
}

const chip = "inline-flex min-h-11 max-w-48 items-center gap-1 truncate rounded-lg bg-foreground/[0.06] py-1 pr-6 pl-2 text-xs";

export function CaptureAttachments({ photos, pending, links, onRemovePhoto, onRemovePending }: CaptureAttachmentsProps) {
  if (links.length === 0 && photos.length === 0 && pending.length === 0) return null;
  return (
    <ul className="flex flex-wrap gap-2">
      {photos.map((att) => (
        <li key={att.url} className="relative">
          {att.kind === "photo" ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img src={att.url} alt="" className="size-16 rounded-lg object-cover" />
          ) : (
            <span className={chip}>
              <Paperclip className="size-3.5 shrink-0" aria-hidden="true" />
              <span className="truncate">{att.name ?? att.url}</span>
            </span>
          )}
          <RemoveButton onClick={() => onRemovePhoto(att.url)} />
        </li>
      ))}
      {pending.map((file, index) => (
        <li key={`${file.name}-${file.lastModified}-${index}`} className="relative">
          <span className={`${chip} text-muted-foreground`} title={t("notes.attachment.pending")}>
            <CloudOff className="size-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate">{file.name}</span>
          </span>
          <RemoveButton onClick={() => onRemovePending(file)} />
        </li>
      ))}
      {links.map((link) => (
        <li key={link.url} className="inline-flex max-w-full items-center gap-1 truncate rounded-lg bg-foreground/[0.06] px-2 py-1 text-xs">
          <Link2 className="size-3.5 shrink-0" aria-hidden="true" />
          <span className="truncate">{link.url}</span>
        </li>
      ))}
    </ul>
  );
}
