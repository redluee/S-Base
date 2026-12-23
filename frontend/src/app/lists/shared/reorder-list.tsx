"use client";

import type { ReactNode } from "react";
import type { Move } from "@/components/motion/reorder-helpers";
import { useReorder } from "@/components/motion/use-reorder";
import { cn } from "@/lib/utils";

export interface ReorderState {
  index: number;
  dragging: boolean;
  reordering: boolean;
}

interface ReorderListProps<T extends { id: string }> {
  rows: T[];
  onMove: (id: string, move: Move<string>) => void;
  render: (row: T, state: ReorderState) => ReactNode;
  className?: string;
  rowClassName?: string;
  label?: string;
}

export function ReorderList<T extends { id: string }>({
  rows,
  onMove,
  render,
  className,
  rowClassName,
  label,
}: ReorderListProps<T>) {
  const reorder = useReorder(
    rows.map((row) => row.id),
    onMove,
  );
  return (
    <ul className={cn("flex flex-col", className)} aria-label={label}>
      {rows.map((row, index) => {
        const { dragging, ...props } = reorder.rowProps(row.id, index);
        return (
          <li
            key={row.id}
            {...props}
            className={cn(
              "relative select-none [-webkit-touch-callout:none]",
              dragging && "z-10 rounded-xl bg-[oklch(0.269_0_0)] ring-1 ring-foreground/10",
              reorder.dragging && "cursor-grabbing",
              rowClassName,
            )}
          >
            {render(row, { index, dragging, reordering: reorder.dragging })}
          </li>
        );
      })}
    </ul>
  );
}
