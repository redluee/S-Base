"use client";

import { ChevronRight, type LucideIcon, Pencil } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { type Fact, Facts } from "./facts";
import { InfoWindow } from "./form-window";
import type { Hue } from "./hues";
import { RowIcon } from "./icon-tile";
import { GROUP, PRIMARY_BUTTON, ROW } from "./styles";

export interface RecordAction {
  icon: LucideIcon;
  /** Of what it leads to; without one it is grey. */
  hue?: Hue;
  label: string;
  /** What it leads to, such as how many invoices there are. */
  detail?: string;
  href?: string;
  onSelect?: () => void;
  danger?: boolean;
}

/** What can be done with a record, one per line. */
export function ActionList({ actions }: { actions: (RecordAction | false | "" | null | undefined)[] }) {
  return (
    <ul className={GROUP}>
      {actions.map((action) => {
        if (!action) return null;
        const { icon, hue = "grey", label, detail, href, onSelect, danger } = action;
        const content = (
          <>
            <RowIcon icon={icon} hue={danger ? "danger" : hue} />
            <span className={cn("min-w-0 flex-1 text-sm font-semibold", danger ? "text-fin-danger" : "text-fin-fg")}>{label}</span>
            {detail && <span className="shrink-0 text-fin-meta text-fin-muted tabular-nums">{detail}</span>}
            {href && <ChevronRight className="size-4 shrink-0 text-fin-muted" aria-hidden="true" />}
          </>
        );
        const className = cn(ROW, "min-h-12 gap-3");
        return (
          <li key={label}>
            {href ? (
              <Link href={href} className={className}>
                {content}
              </Link>
            ) : (
              <button type="button" onClick={onSelect} className={className}>
                {content}
              </button>
            )}
          </li>
        );
      })}
    </ul>
  );
}

/** The button at the bottom of an opened record. */
export function EditButton({ onClick }: { onClick: () => void }) {
  return (
    <Button onClick={onClick} className={cn(PRIMARY_BUTTON, "flex-1")}>
      <Pencil aria-hidden="true" />
      {t("Bewerken")}
    </Button>
  );
}

/** A record that was opened from a list: what is known about it, and below that what can be done with it. */
export function RecordWindow({ title, lead, subtitle, facts, actions, footer, onClose, children }: {
  title: string;
  lead?: ReactNode;
  subtitle?: ReactNode;
  facts: (Fact | false | null | undefined)[];
  actions: (RecordAction | false | "" | null | undefined)[];
  /** The main action, usually an `EditButton`. */
  footer?: ReactNode;
  onClose: () => void;
  children?: ReactNode;
}) {
  return (
    <InfoWindow title={title} lead={lead} subtitle={subtitle} onClose={onClose} footer={footer}>
      <div className="flex flex-col gap-4">
        {children}
        <Facts facts={facts} />
        <ActionList actions={actions} />
      </div>
    </InfoWindow>
  );
}
