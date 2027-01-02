"use client";

import { memo, type HTMLAttributes } from "react";
import type { SList } from "@backend/types/lists";
import { cn } from "@/lib/utils";
import { CategoryTile } from "@/components/motion/category-icon";
import type { TilePreview } from "../engine/previews";
import { listColor } from "../shared/list-theme";
import { TilePreviewView } from "./tile-previews";

interface Props extends Omit<HTMLAttributes<HTMLButtonElement>, "onClick"> {
  list: SList;
  preview: TilePreview;
  onOpen: (origin: DOMRect) => void;
  dragging?: boolean;
  dropTarget?: boolean;
}

export const Tile = memo(function Tile({ list, preview, onOpen, dragging, dropTarget, className, ...rest }: Props) {
  const color = listColor(list);
  return (
    <button
      type="button"
      data-list-tile={list.id}
      onClick={(e) => onOpen(e.currentTarget.getBoundingClientRect())}
      className={cn(
        "flex w-full touch-manipulation flex-col gap-3 rounded-2xl bg-card p-3.5 text-left ring-1 ring-foreground/[0.06] transition-[scale,background-color,box-shadow] duration-200 ease-out select-none [-webkit-touch-callout:none] hover:bg-[color-mix(in_oklab,var(--card),var(--secondary))] active:scale-[0.98] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand",
        dragging && "ring-2 ring-foreground/25",
        dropTarget && "ring-2 ring-foreground/40",
        className,
      )}
      {...rest}
    >
      <span className="flex items-center gap-2.5">
        <CategoryTile icon={list.icon} color={color} />
        <span className="min-w-0 flex-1 text-[15px] leading-snug font-medium text-foreground [overflow-wrap:anywhere]">{list.name}</span>
      </span>
      <span className="block">
        <TilePreviewView preview={preview} color={color} />
      </span>
    </button>
  );
});
