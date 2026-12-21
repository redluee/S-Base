"use client";

import { Camera, Link2, X } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { type Attachment, NOTES_CONTEXTS, type NotesContext } from "@backend/shared/notes";
import { notesApi } from "@/lib/api/notes";
import { t } from "@/lib/lang";
import { captureInherit } from "./project-helpers";
import { useStore } from "./store-context";
import { extractLinks } from "./timeline-helpers";
import { Chip, ContextDot } from "./ui";

export function Capture({ defaultContext, initialText = "" }: { defaultContext: NotesContext | null; initialText?: string }) {
  const store = useStore();
  const [text, setText] = useState(initialText);
  const [context, setContext] = useState<NotesContext | null>(defaultContext ?? store.lastContext);
  const [homeId, setHomeId] = useState("");
  const [photos, setPhotos] = useState<Attachment[]>([]);
  const [notice, setNotice] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);
  const box = useRef<HTMLTextAreaElement>(null);
  const projects = store
    .ofType("project")
    .filter((p) => p.archivedAt === null && p.deletedAt === null && p.data.status !== "done");

  useEffect(() => {
    box.current?.focus();
  }, []);

  const attachPhoto = async (file: File | undefined) => {
    if (!file) return;
    if (!navigator.onLine) {
      setNotice(t("notes.capture.photoOffline"));
      return;
    }
    setUploading(true);
    try {
      const result = await notesApi.uploadFile(file);
      setPhotos((list) => [
        ...list,
        { kind: "photo", url: result.url, hash: result.hash, size: result.size, name: result.name ?? undefined, mime: result.mime ?? undefined },
      ]);
      setNotice(null);
    } catch {
      setNotice(t("notes.capture.photoFailed"));
    } finally {
      setUploading(false);
    }
  };

  const save = () => {
    const body = text.trim();
    if (!body && photos.length === 0) return;
    const home = homeId ? (store.get(homeId) ?? null) : null;
    const inherited = captureInherit(home, context, store.lastContext);
    store.create({
      type: "entry",
      context: inherited.context,
      subcategory: inherited.subcategory,
      private: inherited.private,
      data: {
        text: body,
        attachments: [...photos, ...extractLinks(body)],
        home: home ? { type: "project", id: home.id } : null,
        topics: [],
        pinned: false,
        journal: false,
      },
    });
    if (inherited.context) store.setLastContext(inherited.context);
    setText("");
    setPhotos([]);
    setNotice(t("notes.capture.saved"));
    box.current?.focus();
  };

  const links = extractLinks(text);

  return (
    <section className="flex flex-col gap-3" aria-label={t("notes.capture.label")}>
      <textarea
        ref={box}
        value={text}
        onChange={(e) => setText(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) {
            e.preventDefault();
            save();
          }
        }}
        placeholder={t("notes.capture.placeholder")}
        aria-label={t("notes.capture.label")}
        rows={6}
        className="w-full resize-y rounded-xl border border-border bg-card p-4 text-base outline-none focus:border-foreground/30"
      />
      {links.length > 0 || photos.length > 0 ? (
        <ul className="flex flex-wrap gap-2">
          {photos.map((photo) => (
            <li key={photo.url} className="relative">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img src={photo.url} alt="" className="size-16 rounded-lg object-cover" />
              <button
                type="button"
                aria-label={t("notes.capture.removeAttachment")}
                onClick={() => setPhotos((list) => list.filter((p) => p.url !== photo.url))}
                className="absolute -top-2 -right-2 grid size-11 place-items-center"
              >
                <X className="size-4 rounded-full bg-background" />
              </button>
            </li>
          ))}
          {links.map((link) => (
            <li key={link.url} className="inline-flex max-w-full items-center gap-1 truncate rounded-lg bg-foreground/[0.06] px-2 py-1 text-xs">
              <Link2 className="size-3.5 shrink-0" aria-hidden="true" />
              <span className="truncate">{link.url}</span>
            </li>
          ))}
        </ul>
      ) : null}
      <div className="flex gap-2 overflow-x-auto pb-1" role="group" aria-label={t("notes.capture.context")}>
        <Chip active={context === null} onClick={() => setContext(null)}>
          {t("notes.capture.noContext")}
        </Chip>
        {NOTES_CONTEXTS.map((c) => (
          <Chip key={c} active={context === c} onClick={() => setContext(c)}>
            <ContextDot context={c} />
            {t(`notes.context.${c}`)}
          </Chip>
        ))}
      </div>
      <div className="flex flex-wrap items-center gap-2">
        <select
          value={homeId}
          onChange={(e) => setHomeId(e.target.value)}
          aria-label={t("notes.capture.home")}
          className="min-h-11 rounded-lg border border-border bg-card px-3 text-sm"
        >
          <option value="">{t("notes.capture.noHome")}</option>
          {projects.map((p) => (
            <option key={p.id} value={p.id}>
              {p.data.name}
            </option>
          ))}
        </select>
        <label className="inline-flex min-h-11 cursor-pointer items-center gap-2 rounded-lg px-3 text-sm text-muted-foreground hover:bg-foreground/[0.06]">
          <Camera className="size-4" aria-hidden="true" />
          {uploading ? t("notes.capture.uploading") : t("notes.capture.photo")}
          <input
            type="file"
            accept="image/*"
            capture="environment"
            className="sr-only"
            disabled={uploading}
            onChange={(e) => {
              void attachPhoto(e.target.files?.[0]);
              e.target.value = "";
            }}
          />
        </label>
        <span className="hidden flex-1 text-right text-xs text-muted-foreground md:inline">{t("notes.capture.hint")}</span>
        <button
          type="button"
          onClick={save}
          disabled={uploading}
          className="ml-auto min-h-11 rounded-lg bg-brand px-5 text-sm font-medium text-black disabled:opacity-40 md:ml-0"
        >
          {t("notes.capture.save")}
        </button>
      </div>
      {notice ? (
        <p role="status" className="text-sm text-muted-foreground">
          {notice}
        </p>
      ) : null}
    </section>
  );
}
