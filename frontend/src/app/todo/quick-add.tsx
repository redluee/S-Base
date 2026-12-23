"use client";

import { useEffect, useLayoutEffect, useRef, useState, type FormEvent, type KeyboardEvent, type MouseEvent } from "react";
import { ArrowUp } from "lucide-react";
import { normalizeTodoTitle, TODO_TITLE_MAX } from "@backend/shared/todo";
import { t } from "@/lib/lang";
import { BottomSheet } from "@/components/motion/bottom-sheet";
import { CategoryChips } from "./category-chips";
import { NO_SELECTION, quickAddPreselection, type ChipSelection } from "./chip-state";
import { DuePicker } from "./due-picker";
import { haptic } from "@/components/motion/haptics";
import { armLaunch } from "./task-launch";
import type { SheetOrigin } from "@/components/motion/sheet-morph";
import { useTodoUi } from "./todo-ui";

let quickAddInput: HTMLTextAreaElement | null = null;
let quickAddPanel: HTMLDivElement | null = null;
let quickAddReturn: HTMLElement | null = null;

export function focusQuickAdd(): void {
  if (!quickAddInput) return;
  const active = document.activeElement;
  if (active instanceof HTMLElement && !quickAddPanel?.contains(active)) quickAddReturn = active;
  if (quickAddPanel) quickAddPanel.inert = false;
  quickAddInput.focus({ preventScroll: true });
}

function keepInputFocus(e: MouseEvent<HTMLDivElement>) {
  if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return;
  e.preventDefault();
}

interface QuickAddProps {
  open: boolean;
  origin: SheetOrigin | "instant" | null;
  onClose: () => void;
}

export function QuickAdd({ open, origin, onClose }: QuickAddProps) {
  const { store } = useTodoUi();
  const [title, setTitle] = useState("");
  const [selection, setSelection] = useState<ChipSelection>(NO_SELECTION);
  const [dueDate, setDueDate] = useState<string | null>(null);
  const [wasOpen, setWasOpen] = useState(open);
  const input = useRef<HTMLTextAreaElement>(null);
  const openRef = useRef(open);

  if (open !== wasOpen) {
    setWasOpen(open);
    if (open) {
      setSelection(quickAddPreselection(store.filter, store.categories, store.projects));
      setDueDate(null);
    }
  }

  useEffect(() => {
    openRef.current = open;
    if (open) {
      if (document.activeElement !== input.current) input.current?.focus({ preventScroll: true });
      return;
    }
    if (quickAddReturn?.isConnected) quickAddReturn.focus({ preventScroll: true });
    quickAddReturn = null;
  }, [open]);

  useLayoutEffect(() => {
    const field = input.current;
    if (!field) return;
    field.style.height = "auto";
    field.style.height = `${field.scrollHeight}px`;
  }, [title]);

  const submitOnEnter = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key !== "Enter" || e.shiftKey || e.nativeEvent.isComposing) return;
    e.preventDefault();
    e.currentTarget.form?.requestSubmit();
  };

  const keepTyping = () => {
    const field = input.current;
    if (openRef.current && field && document.activeElement !== field) field.focus({ preventScroll: true });
  };

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const value = normalizeTodoTitle(title);
    if (!value) return;
    armLaunch(e.currentTarget.querySelector("button[type=submit]"), value);
    const submitted = { selection, dueDate };
    setTitle("");
    setSelection(quickAddPreselection(store.filter, store.categories, store.projects));
    setDueDate(null);
    keepTyping();
    const created = await store.actions.create({ title: value, ...submitted.selection, dueDate: submitted.dueDate });
    if (created) haptic("tick");
    else if (!input.current?.value) {
      setTitle(value);
      setSelection(submitted.selection);
      setDueDate(submitted.dueDate);
    }
    keepTyping();
  };

  const onBlur = () => {
    if (!openRef.current && quickAddPanel) quickAddPanel.inert = true;
  };

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      label={t("todo.add")}
      autoFocus={false}
      origin={origin}
      centered
      sheetRef={(el) => {
        quickAddPanel = el;
      }}
    >
      <div className="flex flex-col gap-2 px-4 pt-1" onMouseDown={keepInputFocus}>
        <form onSubmit={submit} className="flex items-end gap-1">
          <textarea
            ref={(el) => {
              input.current = el;
              quickAddInput = el;
            }}
            value={title}
            onChange={(e) => setTitle(e.target.value.replace(/\r?\n/g, " "))}
            onKeyDown={submitOnEnter}
            onBlur={onBlur}
            maxLength={TODO_TITLE_MAX}
            placeholder={t("todo.add.placeholder")}
            aria-label={t("todo.add.placeholder")}
            enterKeyHint="enter"
            autoComplete="off"
            rows={1}
            className="max-h-40 min-h-12 min-w-0 flex-1 resize-none bg-transparent py-3 text-base leading-6 text-foreground outline-none placeholder:text-muted-foreground"
          />
          <div className="flex shrink-0 items-center gap-1 pb-0.5">
            <DuePicker value={dueDate} onChange={setDueDate} />
            <button
              type="submit"
              aria-label={t("todo.add")}
              disabled={!normalizeTodoTitle(title)}
              className="flex size-11 shrink-0 items-center justify-center rounded-full bg-brand text-zinc-950 transition-[opacity,scale] duration-150 active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:opacity-30"
            >
              <ArrowUp className="size-5" />
            </button>
          </div>
        </form>
        <CategoryChips value={selection} onChange={setSelection} />
      </div>
    </BottomSheet>
  );
}
