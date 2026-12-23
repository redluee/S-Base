"use client";

import { useEffect, useRef, useState } from "react";
import { LIST_NOTE_MAX } from "@backend/shared/lists";
import { t } from "@/lib/lang";
import { createDebouncedSaver } from "@/components/motion/block-motion";
import { CopyButton } from "@/components/motion/copy-button";
import { LightMarkdown } from "@/components/motion/light-markdown";
import { useCopy } from "@/components/motion/use-copy";

interface Props {
  value: string;
  onSave: (note: string) => void;
  label?: string;
  placeholder?: string;
}

export function NotesField({ value, onSave, label = t("lists.card.notes"), placeholder = t("lists.card.notesPlaceholder") }: Props) {
  const [draft, setDraft] = useState(value);
  const [editing, setEditing] = useState(false);
  const { state: copyState, copy } = useCopy();
  const area = useRef<HTMLTextAreaElement>(null);
  const saveRef = useRef(onSave);
  const lastSaved = useRef(value);
  const saver = useRef<ReturnType<typeof createDebouncedSaver<string>> | null>(null);

  useEffect(() => {
    saveRef.current = onSave;
  });

  useEffect(() => {
    const instance = createDebouncedSaver<string>((note) => {
      if (note === lastSaved.current) return;
      lastSaved.current = note;
      saveRef.current(note);
    }, 400);
    saver.current = instance;
    return () => {
      instance.flush();
      saver.current = null;
    };
  }, []);

  useEffect(() => {
    if (!editing && value !== lastSaved.current) {
      lastSaved.current = value;
      setDraft(value);
    }
  }, [value, editing]);

  useEffect(() => {
    const el = area.current;
    if (!editing || !el) return;
    el.focus();
    el.setSelectionRange(el.value.length, el.value.length);
  }, [editing]);

  useEffect(() => {
    const el = area.current;
    if (!editing || !el) return;
    el.style.height = "auto";
    el.style.height = `${el.scrollHeight}px`;
  }, [editing, draft]);

  return (
    <section aria-label={label}>
      <div className="flex min-h-11 items-center">
        <h3 className="min-w-0 flex-1 px-1 text-xs text-muted-foreground">{label}</h3>
        {draft.trim() && (
          <CopyButton
            state={copyState}
            label={t("lists.copy")}
            description={t("lists.copy.notes")}
            keepFocus
            onCopy={() => void copy(draft)}
          />
        )}
      </div>
      {editing ? (
        <textarea
          ref={area}
          value={draft}
          maxLength={LIST_NOTE_MAX}
          aria-label={label}
          placeholder={placeholder}
          onChange={(e) => {
            setDraft(e.target.value);
            saver.current?.schedule(e.target.value);
          }}
          onBlur={() => {
            saver.current?.flush();
            setEditing(false);
          }}
          className="min-h-24 w-full resize-none rounded-lg bg-foreground/[0.06] p-3 text-sm leading-relaxed text-foreground outline-none placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand"
        />
      ) : (
        <div
          role="button"
          tabIndex={0}
          onClick={() => {
            if (window.getSelection()?.isCollapsed !== false) setEditing(true);
          }}
          onKeyDown={(e) => {
            if (e.target === e.currentTarget && (e.key === "Enter" || e.key === " ")) {
              e.preventDefault();
              setEditing(true);
            }
          }}
          aria-label={label}
          className="block min-h-11 w-full cursor-text rounded-lg p-3 text-left transition-colors hover:bg-foreground/[0.04] focus-visible:outline-2 focus-visible:outline-brand"
        >
          {draft.trim() ? <LightMarkdown source={draft} /> : <span className="text-sm text-muted-foreground">{placeholder}</span>}
        </div>
      )}
    </section>
  );
}
