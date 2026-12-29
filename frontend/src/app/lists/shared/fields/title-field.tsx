"use client";

import { useEffect, useRef, useState } from "react";
import { LIST_ITEM_TITLE_MAX, normalizeLine } from "@backend/shared/lists";
import { t } from "@/lib/lang";
import { createDebouncedSaver } from "@/components/motion/block-motion";

interface TitleFieldProps {
  value: string;
  onSave: (title: string) => void;
  label?: string;
  className?: string;
}

export function TitleField({ value, onSave, label = t("lists.card.title"), className }: TitleFieldProps) {
  const [title, setTitle] = useState(value);
  const lastSaved = useRef(value);
  const saver = useRef<ReturnType<typeof createDebouncedSaver<string>> | null>(null);
  const save = useRef(onSave);

  useEffect(() => {
    save.current = onSave;
  });

  useEffect(() => {
    const instance = createDebouncedSaver<string>((raw) => {
      const next = normalizeLine(raw);
      if (!next || next === lastSaved.current) return;
      lastSaved.current = next;
      save.current(next);
    }, 400);
    saver.current = instance;
    return () => instance.flush();
  }, []);

  useEffect(() => {
    if (value !== lastSaved.current) {
      lastSaved.current = value;
      setTitle(value);
    }
  }, [value]);

  return (
    <textarea
      value={title}
      rows={1}
      maxLength={LIST_ITEM_TITLE_MAX}
      aria-label={label}
      onChange={(e) => {
        const next = e.target.value.replace(/\n/g, " ");
        setTitle(next);
        saver.current?.schedule(next);
      }}
      onKeyDown={(e) => {
        if (e.key !== "Enter") return;
        e.preventDefault();
        e.currentTarget.blur();
      }}
      onBlur={() => {
        saver.current?.flush();
        if (!title.trim()) setTitle(lastSaved.current);
      }}
      className={
        className ??
        "large-field min-h-11 min-w-0 flex-1 resize-none bg-transparent py-2 text-lg leading-7 font-medium text-pretty text-foreground outline-none field-sizing-content"
      }
    />
  );
}
