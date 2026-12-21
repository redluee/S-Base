import { CloudOff, Download, FileText, Link2 } from "lucide-react";
import type { Attachment } from "@backend/shared/notes";
import { t } from "@/lib/lang";
import { formatFileSize } from "./attachment-helpers";
import { useStore } from "./store-context";

function linkLabel(link: Attachment): string {
  if (link.preview?.title) return link.preview.title;
  try {
    return new URL(link.url).hostname;
  } catch {
    return link.url;
  }
}

export function EntryAttachments({ attachments }: { attachments: Attachment[] }) {
  const of = (kind: Attachment["kind"]) => attachments.filter((a) => a.kind === kind);
  const photos = of("photo");
  const videos = of("video");
  const recordings = of("recording");
  const files = of("file");
  const links = of("link");
  return (
    <div className="min-w-0 space-y-2">
      {photos.length > 0 ? (
        <div className="flex flex-wrap gap-2">
          {photos.map((p) => (
            <a key={p.url} href={p.url} target="_blank" rel="noopener noreferrer" className="inline-flex min-h-11 focus-visible:outline-2 focus-visible:outline-brand">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img src={p.url} alt={p.name ?? ""} loading="lazy" className="size-24 rounded-lg object-cover" />
            </a>
          ))}
        </div>
      ) : null}
      {videos.map((v) => (
        <video
          key={v.url}
          controls
          preload="metadata"
          playsInline
          src={v.url}
          aria-label={v.name ?? t("notes.attachment.video")}
          className="max-h-80 w-full max-w-md rounded-lg bg-black"
        />
      ))}
      {recordings.map((r) => (
        <audio
          key={r.url}
          controls
          preload="metadata"
          src={r.url}
          aria-label={r.name ?? t("notes.attachment.recording")}
          className="w-full max-w-md"
        />
      ))}
      {files.length > 0 ? (
        <div className="flex flex-wrap gap-2">
          {files.map((f) => {
            const size = formatFileSize(f.size);
            return (
              <a
                key={f.url}
                href={f.url}
                download={f.name ?? true}
                aria-label={`${t("notes.attachment.download")}: ${f.name ?? ""}`}
                className="inline-flex min-h-11 max-w-full items-center gap-2 rounded-lg bg-foreground/[0.06] px-3 text-sm focus-visible:outline-2 focus-visible:outline-brand"
              >
                <FileText className="size-4 shrink-0" aria-hidden="true" />
                <span className="truncate">{f.name ?? f.url.split("/").pop()}</span>
                {size ? <span className="shrink-0 text-xs text-muted-foreground">{size}</span> : null}
                <Download className="size-3.5 shrink-0 text-muted-foreground" aria-hidden="true" />
              </a>
            );
          })}
        </div>
      ) : null}
      {links.length > 0 ? (
        <div className="flex flex-wrap gap-2">
          {links.map((l) => (
            <a
              key={l.url}
              href={l.url}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex min-h-8 max-w-full items-center gap-1 rounded-lg bg-foreground/[0.06] px-2 text-xs focus-visible:outline-2 focus-visible:outline-brand"
            >
              <Link2 className="size-3.5 shrink-0" aria-hidden="true" />
              <span className="truncate">{linkLabel(l)}</span>
            </a>
          ))}
        </div>
      ) : null}
    </div>
  );
}

export function PendingUploads({ entryId }: { entryId: string }) {
  const store = useStore();
  const all = store.pendingUploads.get(entryId) ?? [];
  const waiting = all.filter((p) => !p.failed);
  const rejected = all.filter((p) => p.failed);
  if (all.length === 0) return null;
  const label =
    waiting.length === 1
      ? t("notes.attachment.pending")
      : t("notes.attachment.pendingMany", { count: String(waiting.length) });
  return (
    <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
      {waiting.length > 0 ? (
        <span title={waiting.map((p) => p.name).join(", ")} className="inline-flex items-center gap-1 rounded-full bg-foreground/[0.06] px-2 py-0.5">
          <CloudOff className="size-3" aria-hidden="true" />
          {label}
        </span>
      ) : null}
      {rejected.map((p) => (
        <span key={p.id} className="inline-flex items-center gap-1 rounded-full bg-foreground/[0.06] pl-2">
          <CloudOff className="size-3" aria-hidden="true" />
          <span className="max-w-48 truncate">{t("notes.attachment.rejected", { name: p.name })}</span>
          <button
            type="button"
            onClick={() => void store.discardUpload(p.id)}
            className="min-h-11 rounded-full px-3 font-medium text-foreground hover:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
          >
            {t("notes.attachment.discard")}
          </button>
        </span>
      ))}
    </div>
  );
}
