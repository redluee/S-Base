"use client";

import { Menu } from "@base-ui/react/menu";
import { Ellipsis } from "lucide-react";
import Link from "next/link";
import type { ComponentType } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { ROUND_BUTTON } from "./styles";

export interface RowMenuItem {
  icon: ComponentType<{ className?: string }>;
  label: string;
  href?: string;
  onSelect?: () => void;
  danger?: boolean;
  disabled?: boolean;
}

const ITEM =
  "flex min-h-11 cursor-pointer items-center gap-2.5 rounded-xl px-3 text-sm font-medium text-fin-fg outline-none select-none data-disabled:pointer-events-none data-disabled:opacity-50 data-highlighted:bg-fin-line";

/** What is done now and then on the page of one record. Not for the rows of a list: those open, and show it there. */
export function RowMenu({ subject, items, className }: {
  subject: string;
  items: (RowMenuItem | false | "" | null | undefined)[];
  className?: string;
}) {
  return (
    <Menu.Root modal={false}>
      <Menu.Trigger
        aria-label={t("cashflow.actionsFor", { subject })}
        className={cn(
          ROUND_BUTTON,
          "data-popup-open:bg-fin-raised",
          className,
        )}
      >
        <Ellipsis className="size-5" aria-hidden="true" />
      </Menu.Trigger>
      <Menu.Portal>
        <Menu.Positioner align="end" sideOffset={4} collisionPadding={12} className="z-50">
          <Menu.Popup className="min-w-56 rounded-fin-group bg-fin-raised p-1.5 shadow-fin-float outline-none duration-100 data-open:animate-in data-open:fade-in-0 data-open:zoom-in-95">
            {items.map((item) => {
              if (!item) return null;
              const { icon: Icon, label, href, onSelect, danger, disabled } = item;
              const content = (
                <>
                  <Icon className={cn("size-4", !danger && "text-fin-muted")} aria-hidden="true" />
                  {label}
                </>
              );
              if (href) {
                return (
                  <Menu.LinkItem key={label} closeOnClick className={ITEM} render={<Link href={href} />}>
                    {content}
                  </Menu.LinkItem>
                );
              }
              return (
                <Menu.Item key={label} disabled={disabled} onClick={onSelect} className={cn(ITEM, danger && "text-fin-danger")}>
                  {content}
                </Menu.Item>
              );
            })}
          </Menu.Popup>
        </Menu.Positioner>
      </Menu.Portal>
    </Menu.Root>
  );
}
