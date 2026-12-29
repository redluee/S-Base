"use client";

import Link from "next/link";
import type { ComponentType, ReactNode } from "react";
import { cn } from "@/lib/utils";
import { RowMenu, type RowMenuItem } from "./row-menu";
import { CARD, FOCUS, ROW, ROW_FOCUS } from "./styles";

export function RecordList({ label, children }: { label: string; children: ReactNode }) {
  return (
    <ul aria-label={label} className={cn(CARD, "divide-y divide-border overflow-hidden")}>
      {children}
    </ul>
  );
}

const ICON_BUTTON = cn(
  "flex size-9 shrink-0 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-secondary hover:text-foreground max-sm:hidden pointer-coarse:size-11",
  FOCUS,
);

/** One record. The row itself opens it, everything else is in its menu. */
export function RecordRow({ title, details, value, valueNote, attachment, shortcut, onOpen, menu }: {
  title: string;
  /** Lines under the title; within a line, what is empty is left out. */
  details: (string | null | undefined | false)[][];
  value?: string;
  /** What the value stands for, under it. */
  valueNote?: string;
  /** A file that belongs to it, with a button of its own where there is room for one. Null keeps that room empty. */
  attachment?: { icon: ComponentType<{ className?: string }>; label: string; onOpen: () => void } | null;
  /** What belongs to it on another page, with a button of its own where there is room for one. Null keeps that room empty. */
  shortcut?: { icon: ComponentType<{ className?: string }>; label: string; href: string } | null;
  onOpen: () => void;
  menu: (RowMenuItem | false | "" | null | undefined)[];
}) {
  const lines = details.map((line) => line.filter(Boolean).join(" · ")).filter(Boolean);
  return (
    <li className={ROW}>
      <button
        type="button"
        onClick={onOpen}
        className={cn("flex min-w-0 flex-1 cursor-pointer items-start justify-between gap-4 py-3 pl-4 text-left text-sm", ROW_FOCUS)}
      >
        <span className="min-w-0">
          <span className="block font-medium text-foreground wrap-anywhere">
            {title}
            {attachment && <attachment.icon className="ml-1.5 inline size-3.5 text-muted-foreground sm:hidden" aria-hidden="true" />}
          </span>
          {lines.map((line) => (
            <span key={line} className="mt-0.5 block text-muted-foreground wrap-anywhere">
              {line}
            </span>
          ))}
        </span>
        {value && (
          <span className="shrink-0 text-right">
            <span className="block font-medium whitespace-nowrap text-foreground tabular-nums">{value}</span>
            {valueNote && <span className="mt-0.5 block text-muted-foreground">{valueNote}</span>}
          </span>
        )}
      </button>
      {(attachment === null || shortcut === null) && <span className="w-9 shrink-0 max-sm:hidden pointer-coarse:w-11" />}
      {attachment && (
        <button
          type="button"
          onClick={attachment.onOpen}
          aria-label={attachment.label}
          title={attachment.label}
          className={ICON_BUTTON}
        >
          <attachment.icon className="size-4" aria-hidden="true" />
        </button>
      )}
      {shortcut && (
        <Link href={shortcut.href} aria-label={shortcut.label} title={shortcut.label} className={ICON_BUTTON}>
          <shortcut.icon className="size-4" aria-hidden="true" />
        </Link>
      )}
      <RowMenu subject={title} items={menu} />
    </li>
  );
}
