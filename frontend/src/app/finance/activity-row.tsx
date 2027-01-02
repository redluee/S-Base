"use client";

import type { CSSProperties } from "react";
import type { FinanceTransaction } from "@backend/types/finance";
import { t } from "@/lib/lang";
import { activityAmount, activityKind } from "./lib/finance-activity";
import { formatDayLabel } from "./lib/finance-format";
import { ShapeIcon } from "./shapes";
import { cx } from "./ui";

const kindShape = { in: "circle", out: "square", transfer: "diamond" } as const;
const kindColour = { in: "text-fin-income", out: "text-fin-out", transfer: "text-fin-transfer" } as const;

interface ActivityRowProps {
  entry: FinanceTransaction;
  meta: string;
  accountName: string;
  open: boolean;
  onToggle: () => void;
  style: CSSProperties;
}

/** One Activity row. Rows with a description toggle an inline detail block (full date, account, description). */
export function ActivityRow({ entry, meta, accountName, open, onToggle, style }: ActivityRowProps) {
  const kind = activityKind(entry);
  const description = entry.description.trim();
  const detailsId = `activity-row-${entry.id}`;
  const summary = (
    <span className="flex w-full items-center gap-3.5">
      <span className={kindColour[kind]}><ShapeIcon shape={kindShape[kind]} /></span>
      <span className="flex min-w-0 flex-1 flex-col gap-0.5">
        <span className="truncate text-fin-body font-semibold text-fin-fg">{entry.name.trim() || t("finance.transactions.unnamed")}</span>
        <span className="truncate text-fin-meta font-medium text-fin-muted">{meta}</span>
      </span>
      <span className={cx("fin-num flex-none text-base", kind === "in" ? "text-fin-income" : "text-fin-fg")}>{activityAmount(entry)}</span>
    </span>
  );

  if (!description)
    return <li style={style} className="flex animate-fin-row bg-fin-surface px-4 py-3.5">{summary}</li>;

  return (
    <li style={style} className="flex animate-fin-row flex-col bg-fin-surface">
      <button
        type="button"
        aria-expanded={open}
        aria-controls={detailsId}
        onClick={onToggle}
        className="fin-focus flex min-h-11 w-full cursor-pointer px-4 py-3.5 text-left"
      >
        {summary}
      </button>
      <div id={detailsId} hidden={!open} className="pr-4 pb-3.5 pl-[46px] text-fin-meta text-fin-muted">
        <p>{formatDayLabel(entry.date)} · {accountName}{entry.method && ` · ${t(`finance.method.${entry.method}`)}`}</p>
        <p className="mt-1 break-words whitespace-pre-wrap text-fin-subtle">{description}</p>
      </div>
    </li>
  );
}
