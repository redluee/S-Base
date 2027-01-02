"use client";

import { useEffect } from "react";
import { X } from "lucide-react";
import { t } from "@/lib/lang";
import { useBlockMorph } from "@/components/motion/use-block-morph";
import { useLists } from "../lists-context";
import type { CardSpec } from "./card-spec";
import { ImageField } from "./fields/image-field";
import { LinkField } from "./fields/link-field";
import { NotesField } from "./fields/notes-field";
import { TitleField } from "./fields/title-field";
import { displayTitle } from "./parsers";
import { listColor } from "./list-theme";

interface Props {
  itemId: string | null;
  origin: DOMRect | null;
  spec: (kind: "wishlist" | "checklist" | "collection") => CardSpec;
  onClose: () => void;
}

export function ItemCard({ itemId, origin, spec, onClose }: Props) {
  const { index } = useLists();
  const item = itemId === null ? undefined : index.item(itemId);
  const gone = itemId !== null && !item;

  useEffect(() => {
    if (gone) onClose();
  }, [gone, onClose]);

  const list = item ? index.list(item.listId) : undefined;
  if (!item || !list) return null;
  return <Card key={item.id} itemId={item.id} spec={spec(list.kind)} origin={origin} onClose={onClose} />;
}

function Card({ itemId, spec, origin, onClose }: { itemId: string; spec: CardSpec; origin: DOMRect | null; onClose: () => void }) {
  const { index, actions } = useLists();
  const { card, backdrop, content, close, grabber } = useBlockMorph({
    origin,
    beforeClose: () => (document.activeElement as HTMLElement | null)?.blur(),
    onClosed: onClose,
  });
  const item = index.item(itemId);
  const list = item ? index.list(item.listId) : undefined;
  if (!item || !list) return null;
  const color = listColor(list);
  const patch = (values: Parameters<typeof actions.patch<"items">>[2]) => actions.patch("items", item.id, values);
  const { Before, After, features } = spec;

  return (
    <div className="stick-bottom fixed inset-0 z-50">
      <div ref={backdrop} aria-hidden onClick={() => close()} className="absolute inset-0 bg-always-black/50 backdrop-blur-md light:bg-(--sb-backdrop)" />
      <div className="pointer-events-none absolute inset-0 flex items-end justify-center p-3 sm:items-center sm:p-4">
        <div
          ref={card}
          role="dialog"
          aria-modal="true"
          aria-label={displayTitle(item)}
          tabIndex={-1}
          className="pointer-events-auto outline-none flex max-h-[88dvh] w-full max-w-[640px] flex-col overflow-hidden rounded-2xl bg-card lg:max-w-[760px]"
        >
          <div {...grabber} className="flex h-6 shrink-0 touch-none cursor-grab items-center justify-center sm:hidden" aria-hidden>
            <span className="h-1 w-10 rounded-full bg-muted-foreground/40" />
          </div>
          <div ref={content} className="flex-1 space-y-4 overflow-y-auto overscroll-contain px-4 pb-5 sm:pt-4">
            <div className="flex items-start gap-1">
              <span className="mt-4 mr-2 size-3 shrink-0 rounded-full" style={{ backgroundColor: color }} aria-hidden />
              <TitleField value={displayTitle(item)} onSave={(title) => patch({ title })} />
              <button
                type="button"
                aria-label={t("lists.card.close")}
                onClick={() => close()}
                className="flex size-11 shrink-0 items-center justify-center rounded-full text-muted-foreground hover:text-foreground focus-visible:outline-2 focus-visible:outline-brand"
              >
                <X className="size-5" />
              </button>
            </div>
            {Before && <Before item={item} list={list} color={color} />}
            {features.image && <ImageField id={item.id} imageUrl={item.imageUrl} label={displayTitle(item)} />}
            {features.link && <LinkField id={item.id} url={item.url} onSave={(url) => patch({ url })} />}
            {features.notes && <NotesField value={item.note} onSave={(note) => patch({ note })} />}
            {After && <After item={item} list={list} color={color} />}
          </div>
        </div>
      </div>
    </div>
  );
}
