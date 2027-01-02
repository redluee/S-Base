"use client";

import { useEffect, useLayoutEffect, useRef, useState, type ClipboardEvent, type FormEvent, type KeyboardEvent, type MouseEvent } from "react";
import { ArrowUp, Check } from "lucide-react";
import { ITEM_STATUSES, LIST_ITEM_TITLE_MAX, type ItemStatus } from "@backend/shared/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { BottomSheet } from "@/components/motion/bottom-sheet";
import { Chip } from "@/components/motion/chip";
import { haptic } from "@/components/motion/haptics";
import type { SheetOrigin } from "@/components/motion/sheet-morph";
import { CategoryIcon } from "@/components/motion/category-icon";
import { useLists } from "../lists-context";
import type { QuickAddRequest } from "../lists-ui";
import { listColor } from "./list-theme";
import { defaultParser, needsPreview, parseLines, pastedLines } from "./quick-add-state";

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
  if (e.target instanceof HTMLElement && e.target.closest("[data-keep-focus='false']")) return;
  e.preventDefault();
}

interface Props {
  open: boolean;
  request: QuickAddRequest | null;
  origin: SheetOrigin | "instant" | null;
  onClose: () => void;
}

export function QuickAdd({ open, request, origin, onClose }: Props) {
  const { index, actions } = useLists();
  const list = request ? index.list(request.listId) : undefined;
  const [text, setText] = useState("");
  const [groupId, setGroupId] = useState<string | null>(null);
  const [status, setStatus] = useState<ItemStatus>("open");
  const [pasted, setPasted] = useState<string[] | null>(null);
  const [added, setAdded] = useState(0);
  const [wasOpen, setWasOpen] = useState(open);
  const input = useRef<HTMLTextAreaElement>(null);
  const confirm = useRef<HTMLButtonElement>(null);
  const openRef = useRef(open);

  if (open !== wasOpen) {
    setWasOpen(open);
    if (!open) setPasted(null);
    if (open && request) {
      setGroupId(request.groupId ?? null);
      setStatus(request.status ?? "open");
      setPasted(null);
      setAdded(0);
      setText("");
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

  const confirming = pasted !== null;
  useEffect(() => {
    if (!openRef.current) return;
    (confirming ? confirm.current : input.current)?.focus({ preventScroll: true });
  }, [confirming]);

  useLayoutEffect(() => {
    const field = input.current;
    if (!field) return;
    field.style.height = "auto";
    field.style.height = `${field.scrollHeight}px`;
  }, [text]);

  const keepTyping = () => {
    const field = input.current;
    if (openRef.current && field && document.activeElement !== field) field.focus({ preventScroll: true });
  };

  const add = (lines: string[]) => {
    if (!request || !list) return;
    const parse = request.parse ?? defaultParser(list);
    const inputs = parseLines(lines, parse).map((entry) => ({
      ...entry,
      groupId,
      at: request.at,
      ...(list.style === "stages" ? { status } : {}),
    }));
    if (inputs.length === 0) return;
    const created = actions.createItems(list.id, inputs);
    for (const item of created) if (needsPreview(list, item)) void actions.preview(item.id, true);
    setAdded((n) => n + created.length);
    haptic("tick");
  };

  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (text.trim()) {
      add([text]);
      setText("");
    }
    keepTyping();
  };

  const onKeyDown = (e: KeyboardEvent<HTMLTextAreaElement>) => {
    if (e.key !== "Enter" || e.shiftKey || e.nativeEvent.isComposing) return;
    e.preventDefault();
    e.currentTarget.form?.requestSubmit();
  };

  const onPaste = (e: ClipboardEvent<HTMLTextAreaElement>) => {
    const lines = pastedLines(e.clipboardData.getData("text"));
    if (!lines) return;
    e.preventDefault();
    setPasted(lines);
  };

  const groups = list ? index.groupsOf(list.id) : [];
  const color = list ? listColor(list) : "var(--sb-brand)";
  const placeholder = request?.placeholder ?? t(`lists.add.placeholder.${list?.kind ?? "wishlist"}`);

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      label={t("lists.add.title", { name: list?.name ?? "" })}
      autoFocus={false}
      origin={origin}
      centered
      sheetRef={(el) => {
        quickAddPanel = el;
      }}
    >
      <div className="flex flex-col gap-2 px-4 pt-1" onMouseDown={keepInputFocus}>
        <div className="flex min-h-6 items-center gap-2 text-xs text-muted-foreground">
          {list && <CategoryIcon icon={list.icon} color={color} className="size-3.5" />}
          <span className="min-w-0 flex-1 truncate">{list?.name}</span>
          <span aria-live="polite" className={cn("flex items-center gap-1 tabular-nums transition-opacity", added === 0 && "opacity-0")}>
            <Check className="size-3.5" style={{ color }} aria-hidden="true" />
            {t("lists.add.added", { count: String(added) })}
          </span>
        </div>
        {pasted ? (
          <div className="flex flex-col gap-2 rounded-xl bg-foreground/[0.06] p-3" role="group" aria-label={t("lists.add.pasteTitle")}>
            <p className="text-sm text-foreground">{t("lists.add.pasteCount", { count: String(pasted.length) })}</p>
            <ul className="max-h-28 overflow-y-auto text-xs text-muted-foreground">
              {pasted.slice(0, 6).map((line, i) => (
                <li key={`${i}-${line}`} className="truncate">
                  {line}
                </li>
              ))}
              {pasted.length > 6 && <li>{t("lists.add.pasteMore", { count: String(pasted.length - 6) })}</li>}
            </ul>
            <div className="flex gap-2" data-keep-focus="false">
              <button
                type="button"
                data-keep-focus="false"
                onClick={() => setPasted(null)}
                className="min-h-11 flex-1 rounded-full bg-foreground/[0.06] px-4 text-sm text-foreground focus-visible:outline-2 focus-visible:outline-brand"
              >
                {t("lists.add.pasteCancel")}
              </button>
              <button
                ref={confirm}
                type="button"
                data-keep-focus="false"
                onClick={() => {
                  add(pasted);
                  setPasted(null);
                }}
                className="min-h-11 flex-1 rounded-full px-4 text-sm font-medium text-zinc-950 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
                style={{ backgroundColor: color }}
              >
                {t("lists.add.pasteConfirm", { count: String(pasted.length) })}
              </button>
            </div>
          </div>
        ) : (
          <form onSubmit={submit} className="flex items-end gap-1">
            <textarea
              ref={(el) => {
                input.current = el;
                quickAddInput = el;
              }}
              value={text}
              onChange={(e) => setText(e.target.value.replace(/\r?\n/g, " "))}
              onKeyDown={onKeyDown}
              onPaste={onPaste}
              onBlur={() => {
                if (!openRef.current && quickAddPanel) quickAddPanel.inert = true;
              }}
              maxLength={LIST_ITEM_TITLE_MAX}
              placeholder={placeholder}
              aria-label={placeholder}
              enterKeyHint="enter"
              autoComplete="off"
              rows={1}
              className="max-h-40 min-h-12 min-w-0 flex-1 resize-none bg-transparent py-3 text-base leading-6 text-foreground outline-none placeholder:text-muted-foreground"
            />
            <button
              type="submit"
              aria-label={t("lists.add.submit")}
              disabled={!text.trim()}
              className="mb-0.5 flex size-11 shrink-0 items-center justify-center rounded-full text-zinc-950 transition-[opacity,scale] duration-150 active:scale-95 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:opacity-30"
              style={{ backgroundColor: color }}
            >
              <ArrowUp className="size-5" />
            </button>
          </form>
        )}
        {(groups.length > 0 || list?.style === "stages") && (
          <div className="-mx-1 flex gap-1 overflow-x-auto px-1 pb-1" role="group" aria-label={t("lists.add.where")}>
            {list?.style === "stages"
              ? ITEM_STATUSES.map((value) => (
                  <Chip key={value} active={status === value} onClick={() => setStatus(value)}>
                    {t(`lists.status.${value}`)}
                  </Chip>
                ))
              : (
                <>
                  <Chip active={groupId === null} onClick={() => setGroupId(null)}>
                    {t("lists.group.none")}
                  </Chip>
                  {groups.map((group) => (
                    <Chip key={group.id} active={groupId === group.id} onClick={() => setGroupId(group.id)}>
                      {group.name}
                    </Chip>
                  ))}
                </>
              )}
          </div>
        )}
      </div>
    </BottomSheet>
  );
}
