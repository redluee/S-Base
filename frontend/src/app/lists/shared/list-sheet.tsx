"use client";

import { useState } from "react";
import { ArrowLeft } from "lucide-react";
import { COLLECTION_STYLES, LIST_NAME_MAX, normalizeLine, type CollectionStyle, type ListKind } from "@backend/shared/lists";
import { DEFAULT_TODO_ICON, TODO_COLORS, TODO_PALETTE, type TodoColor, type TodoIcon } from "@backend/shared/todo";
import type { SList } from "@backend/types/lists";
import { readableColor } from "@/lib/readable-color";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { BottomSheet } from "@/components/motion/bottom-sheet";
import { IconPicker, PalettePicker } from "@/components/motion/palette-picker";
import type { SheetOrigin } from "@/components/motion/sheet-morph";
import { ConfirmDialog } from "@/components/ui/confirm-dialog";
import { useLists } from "../lists-context";
import { KindArt } from "./kind-art";
import { pillButton, tint } from "./list-theme";

const KINDS: ListKind[] = ["wishlist", "checklist", "collection"];

interface Props {
  open: boolean;
  nonce: number;
  listId: string | null;
  initialKind?: ListKind | null;
  origin: SheetOrigin | "instant" | null;
  onClose: () => void;
  onCreated: (list: SList) => void;
  onDeleted: (list: SList) => void;
}

function freeColor(lists: SList[]): TodoColor {
  const used = new Set(lists.map((list) => list.color));
  return TODO_COLORS.find((color) => !used.has(color)) ?? TODO_COLORS[lists.length % TODO_COLORS.length];
}

export function ListSheet(props: Props) {
  const { open, listId, origin, onClose } = props;
  const { index } = useLists();
  const existing = listId ? index.list(listId) : undefined;
  return (
    <BottomSheet open={open} onClose={onClose} label={t(existing ? "lists.sheet.edit" : "lists.sheet.new")} origin={origin} centered>
      <SheetBody key={props.nonce} {...props} existing={existing} />
    </BottomSheet>
  );
}

function SheetBody({ existing, initialKind, onClose, onCreated, onDeleted }: Props & { existing: SList | undefined }) {
  const { index, actions } = useLists();
  const [kind, setKind] = useState<ListKind | null>(existing?.kind ?? initialKind ?? null);
  const [name, setName] = useState(existing?.name ?? "");
  const [style, setStyle] = useState<CollectionStyle>(existing?.style ?? "plain");
  const [color, setColor] = useState<TodoColor>(existing?.color ?? freeColor(index.lists));
  const [icon, setIcon] = useState<TodoIcon>(existing?.icon ?? DEFAULT_TODO_ICON);
  const [confirming, setConfirming] = useState(false);
  const hex = readableColor(TODO_PALETTE[color]);
  const cleanName = normalizeLine(name);

  const patch = (values: Parameters<typeof actions.patch<"lists">>[2]) => {
    if (existing) actions.patch("lists", existing.id, values);
  };

  if (!kind) {
    return (
      <div className="flex min-h-0 flex-col gap-3 overflow-y-auto overscroll-contain px-4 pb-5">
        <h2 className="px-1 font-display text-xl text-foreground">{t("lists.sheet.kindTitle")}</h2>
        <div className="grid grid-cols-1 gap-2 sm:grid-cols-3" role="group" aria-label={t("lists.sheet.kindTitle")}>
          {KINDS.map((value) => (
            <button
              key={value}
              type="button"
              onClick={() => setKind(value)}
              className="flex min-h-11 flex-row items-center gap-3 rounded-2xl bg-foreground/[0.04] p-3 text-left ring-1 ring-foreground/[0.08] transition-[background-color,scale] duration-150 hover:bg-foreground/[0.08] active:scale-[0.98] focus-visible:outline-2 focus-visible:outline-brand sm:flex-col sm:items-start"
              style={{ color: hex }}
            >
              <KindArt kind={value} />
              <span className="flex min-w-0 flex-col gap-0.5">
                <span className="text-[15px] font-medium text-foreground">{t(`lists.kind.${value}`)}</span>
                <span className="text-xs text-pretty text-muted-foreground">{t(`lists.kind.${value}.hint`)}</span>
              </span>
            </button>
          ))}
        </div>
      </div>
    );
  }

  const save = () => {
    if (!cleanName) return;
    const created = actions.createList({ name: cleanName, kind, style: kind === "collection" ? style : null, color, icon });
    onCreated(created);
    onClose();
  };

  return (
    <form
      className="flex min-h-0 flex-1 flex-col"
      onSubmit={(e) => {
        e.preventDefault();
        if (!existing) save();
        else onClose();
      }}
    >
      <div className="flex min-h-0 flex-col gap-4 overflow-y-auto overscroll-contain px-4 pb-1">
        <div className="flex items-center gap-1">
          {!existing && (
            <button
              type="button"
              onClick={() => setKind(null)}
              aria-label={t("lists.sheet.back")}
              className="-ml-2 flex size-11 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
            >
              <ArrowLeft className="size-5" aria-hidden="true" />
            </button>
          )}
          <h2 className="min-w-0 flex-1 font-display text-xl text-foreground">{t(existing ? "lists.sheet.edit" : "lists.sheet.new")}</h2>
          <span className="flex items-center gap-2 text-xs text-muted-foreground" style={{ color: hex }}>
            <KindArt kind={kind} />
          </span>
        </div>
        <label className="flex flex-col gap-1 text-xs text-muted-foreground">
          {t("lists.sheet.name")}
          <input
            value={name}
            maxLength={LIST_NAME_MAX}
            autoFocus={!existing}
            placeholder={t(`lists.sheet.namePlaceholder.${kind}`)}
            onChange={(e) => setName(e.target.value)}
            onBlur={() => cleanName && cleanName !== existing?.name && patch({ name: cleanName })}
            className="min-h-12 rounded-xl bg-foreground/[0.06] px-3 text-base text-foreground outline-none placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand"
          />
        </label>
        {kind === "collection" && (
          <div role="radiogroup" aria-label={t("lists.sheet.style")} className="grid grid-cols-2 gap-2">
            {COLLECTION_STYLES.map((value) => (
              <button
                key={value}
                type="button"
                role="radio"
                aria-checked={style === value}
                disabled={existing !== undefined}
                onClick={() => setStyle(value)}
                className={cn(
                  "flex min-h-11 flex-col items-start rounded-xl p-3 text-left ring-1 transition-colors focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-60",
                  style === value ? "ring-2" : "bg-foreground/[0.04] ring-foreground/[0.08] hover:bg-foreground/[0.08]",
                )}
                style={style === value ? { backgroundColor: tint(hex, 14), ["--tw-ring-color" as string]: hex } : undefined}
              >
                <span className="text-sm font-medium text-foreground">{t(`lists.style.${value}`)}</span>
                <span className="text-xs text-muted-foreground">{t(`lists.style.${value}.hint`)}</span>
              </button>
            ))}
          </div>
        )}
        <PalettePicker
          value={color}
          label={t("lists.sheet.color")}
          colorLabel={(value) => t(`todo.color.${value}`)}
          onChange={(value) => {
            setColor(value);
            patch({ color: value });
          }}
        />
        <IconPicker
          value={icon}
          color={hex}
          label={t("lists.sheet.icon")}
          iconLabel={(value) => t(`todo.icon.${value}`)}
          onChange={(value) => {
            setIcon(value);
            patch({ icon: value });
          }}
        />
      </div>
      <div className="flex shrink-0 flex-col-reverse gap-2 px-4 pt-3 sm:flex-row sm:justify-between">
        {existing ? (
          <button type="button" onClick={() => setConfirming(true)} className={cn(pillButton, "justify-center text-red-400")}>
            {t("lists.sheet.delete")}
          </button>
        ) : (
          <span />
        )}
        <button
          type="submit"
          disabled={!existing && !cleanName}
          className="min-h-11 rounded-full px-6 text-sm font-medium text-zinc-950 transition-[opacity,scale] duration-150 active:scale-[0.97] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:opacity-30"
          style={{ backgroundColor: hex }}
        >
          {t(existing ? "lists.sheet.done" : "lists.sheet.create")}
        </button>
      </div>
      {existing && (
        <ConfirmDialog
          open={confirming}
          title={t("lists.sheet.deleteTitle", { name: existing.name })}
          description={t("lists.sheet.deleteBody", { count: String(index.itemsOf(existing.id).length) })}
          confirmLabel={t("lists.sheet.delete")}
          cancelLabel={t("lists.cancel")}
          tone="destructive"
          onCancel={() => setConfirming(false)}
          onConfirm={() => {
            setConfirming(false);
            actions.remove("lists", existing.id);
            onDeleted(existing);
            onClose();
          }}
        />
      )}
    </form>
  );
}
