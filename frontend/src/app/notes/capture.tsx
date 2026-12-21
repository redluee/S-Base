"use client";

import { Mic, Paperclip, Square } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { type Attachment, NOTES_CONTEXTS, type NotesContext } from "@backend/shared/notes";
import { notesApi } from "@/lib/api/notes";
import { t } from "@/lib/lang";
import { formatElapsed } from "./attachment-helpers";
import { CaptureAttachments } from "./capture-attachments";
import { CAPTURE_SAVED_KEY, type CaptureKind, convertCapturedEntry } from "./capture-actions";
import { attachmentFromUpload, isNetworkFailure } from "./engine/pending-uploads";
import { KeyboardToolbar } from "./keyboard-toolbar";
import { useRecorder } from "./use-recorder";
import { captureInherit } from "./project-helpers";
import { useStore } from "./store-context";
import { extractLinks } from "./timeline-helpers";
import { Chip, ContextDot, type ToastState } from "./ui";

interface CaptureProps {
  defaultContext: NotesContext | null;
  initialText?: string;
  onToast?: (toast: ToastState) => void;
}

export function Capture({ defaultContext, initialText = "", onToast }: CaptureProps) {
  const store = useStore();
  const [text, setText] = useState(initialText);
  const [chosen, setContext] = useState<NotesContext | null | undefined>(undefined);
  const context = chosen === undefined ? (defaultContext ?? store.lastContext) : chosen;
  const [homeId, setHomeId] = useState("");
  const [photos, setPhotos] = useState<Attachment[]>([]);
  const [pending, setPending] = useState<File[]>([]);
  const [focused, setFocused] = useState(false);
  const recorder = useRecorder();
  const [notice, setNotice] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);
  const box = useRef<HTMLTextAreaElement>(null);
  const projects = store
    .ofType("project")
    .filter((p) => p.archivedAt === null && p.deletedAt === null && p.data.status !== "done");

  useEffect(() => {
    box.current?.focus();
  }, []);

  const upload = async (files: File[]) => {
    if (files.length === 0) return;
    const keep = (rest: File[]) => {
      setPending((list) => [...list, ...rest]);
      setNotice(t("notes.capture.attachQueued"));
    };
    if (!navigator.onLine) return keep(files);
    setUploading(true);
    let index = 0;
    try {
      for (; index < files.length; index += 1) {
        const file = files[index];
        const attachment = attachmentFromUpload(await notesApi.uploadFile(file), file);
        setPhotos((list) => [...list, attachment]);
      }
      setNotice(null);
    } catch (error) {
      if (isNetworkFailure(error)) keep(files.slice(index));
      else setNotice(t("notes.capture.attachFailed"));
    } finally {
      setUploading(false);
    }
  };

  const toggleRecording = async () => {
    if (recorder.recording) {
      await upload([await recorder.stop()].filter((file): file is File => file !== null));
      return;
    }
    const error = await recorder.start();
    setNotice(error === "denied" ? t("notes.capture.recordDenied") : error ? t("notes.capture.recordFailed") : null);
  };

  const create = () => {
    const body = text.trim();
    if (!body && photos.length === 0 && pending.length === 0) return null;
    const home = homeId ? (store.get(homeId) ?? null) : null;
    const inherited = captureInherit(home, context, store.lastContext);
    const entry = store.create({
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
    if (pending.length > 0) void store.queueUploads(entry.id, pending);
    setText("");
    setPhotos([]);
    setPending([]);
    box.current?.focus();
    return entry;
  };

  const save = () => {
    if (create()) setNotice(t("notes.capture.saved"));
  };

  const saveAs = (kind: CaptureKind) => {
    if (!text.trim()) return;
    const entry = create();
    if (!entry) return;
    const made = convertCapturedEntry(store, entry, kind);
    const message = t(CAPTURE_SAVED_KEY[kind]);
    if (!onToast) {
      setNotice(message);
      return;
    }
    setNotice(null);
    onToast({ message, undo: () => store.remove(made) });
  };

  const links = extractLinks(text);

  return (
    <section className="flex flex-col gap-3" aria-label={t("notes.capture.label")}>
      <textarea
        ref={box}
        value={text}
        onChange={(e) => setText(e.target.value)}
        onFocus={() => setFocused(true)}
        onBlur={() => setFocused(false)}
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
      <CaptureAttachments
        photos={photos}
        pending={pending}
        links={links}
        onRemovePhoto={(url) => setPhotos((list) => list.filter((p) => p.url !== url))}
        onRemovePending={(file) => setPending((list) => list.filter((f) => f !== file))}
      />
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
          <Paperclip className="size-4" aria-hidden="true" />
          {uploading ? t("notes.capture.uploading") : t("notes.capture.attach")}
          <input
            type="file"
            multiple
            className="sr-only"
            disabled={uploading || recorder.recording}
            onChange={(e) => {
              void upload([...(e.target.files ?? [])]);
              e.target.value = "";
            }}
          />
        </label>
        {recorder.supported ? (
          <button
            type="button"
            onClick={() => void toggleRecording()}
            disabled={uploading}
            aria-label={recorder.recording ? t("notes.capture.recordStop") : t("notes.capture.record")}
            className="inline-flex min-h-11 items-center gap-2 rounded-lg px-3 text-sm text-muted-foreground hover:bg-foreground/[0.06] disabled:opacity-40 focus-visible:outline-2 focus-visible:outline-brand"
          >
            {recorder.recording ? <Square className="size-4 fill-current text-red-500" aria-hidden="true" /> : <Mic className="size-4" aria-hidden="true" />}
            {recorder.recording ? (
              <span role="timer" aria-label={t("notes.capture.recording")}>
                {formatElapsed(recorder.elapsed)}
              </span>
            ) : (
              t("notes.capture.record")
            )}
          </button>
        ) : null}
        <span className="hidden flex-1 text-right text-xs text-muted-foreground md:inline">{t("notes.capture.hint")}</span>
        <button
          type="button"
          onClick={save}
          disabled={uploading || recorder.recording}
          className="ml-auto min-h-11 rounded-lg bg-brand px-5 text-sm font-medium text-black disabled:opacity-40 md:ml-0 focus-visible:outline-2 focus-visible:outline-brand"
        >
          {t("notes.capture.save")}
        </button>
      </div>
      {notice ? (
        <p role="status" className="text-sm text-muted-foreground">
          {notice}
        </p>
      ) : null}
      <KeyboardToolbar focused={focused} disabled={uploading} onPick={saveAs} />
    </section>
  );
}
