"use client";

import { Menu } from "@base-ui/react/menu";
import { Ellipsis } from "lucide-react";
import Link from "next/link";
import type { ComponentType } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FOCUS } from "./styles";

export interface RowMenuItem {
  icon: ComponentType<{ className?: string }>;
  label: string;
  href?: string;
  onSelect?: () => void;
  danger?: boolean;
  disabled?: boolean;
}

const ITEM =
  "flex min-h-9 cursor-pointer items-center gap-2.5 rounded-lg px-2.5 text-sm text-foreground outline-none select-none data-disabled:pointer-events-none data-disabled:opacity-50 data-highlighted:bg-secondary pointer-coarse:min-h-11";

/** Everything that can be done with one record. `subject` tells the menus of a list apart. */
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
          "flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-secondary hover:text-foreground data-popup-open:bg-secondary data-popup-open:text-foreground sm:size-9 pointer-coarse:size-11",
          FOCUS,
          className,
        )}
      >
        <Ellipsis className="size-5" aria-hidden="true" />
      </Menu.Trigger>
      <Menu.Portal>
        <Menu.Positioner align="end" sideOffset={4} collisionPadding={12} className="z-50">
          <Menu.Popup className="min-w-52 rounded-xl bg-popover p-1 ring-1 ring-foreground/15 outline-none duration-100 data-open:animate-in data-open:fade-in-0 data-open:zoom-in-95">
            {items.map((item) => {
              if (!item) return null;
              const { icon: Icon, label, href, onSelect, danger, disabled } = item;
              const content = (
                <>
                  <Icon className={cn("size-4", !danger && "text-muted-foreground")} aria-hidden="true" />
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
                <Menu.Item key={label} disabled={disabled} onClick={onSelect} className={cn(ITEM, danger && "text-destructive")}>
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
