import { ChevronRight } from "lucide-react";
import Link from "next/link";
import { type CSSProperties, type ReactNode, type Ref, useState } from "react";
import { cn } from "@/lib/utils";
import { GROUP, ONE_LINE, ROW, SECTION_TITLE } from "./styles";

/** Only what needs attention gets a colour. */
export type Tone = "quiet" | "danger";
const TONES: Record<Tone, string> = { quiet: "text-fin-muted", danger: "text-fin-danger" };

/** Rows after this one come in together with it: nobody waits for a long list. */
const LAST_DELAYED = 12;
const ROW_DELAY = 28;
/** Comes in a moment after the row above it. */
export const rowDelay = (index: number): CSSProperties => ({ animationDelay: `${Math.min(index, LAST_DELAYED) * ROW_DELAY}ms` });

/** Rows that belong together, with what they have in common above them. */
export function RowGroup({ label, total, hideLabel = false, children }: {
  label: string;
  total?: string;
  /** For a page that has only one group: its title already says it. */
  hideLabel?: boolean;
  children: ReactNode;
}) {
  return (
    <section aria-label={label} className="flex flex-col gap-2">
      {!hideLabel && (
        <div className="flex items-baseline justify-between gap-3 px-1">
          <h2 className={SECTION_TITLE}>{label}</h2>
          {total && <p className="text-fin-meta font-medium text-fin-muted tabular-nums">{total}</p>}
        </div>
      )}
      <ul aria-label={label} className={GROUP}>
        {children}
      </ul>
    </section>
  );
}

/** The last line of a group: to the list that has the rest. */
export function LinkRow({ href, icon, label, detail }: { href: string; icon?: ReactNode; label: string; detail?: string }) {
  return (
    <li>
      <Link href={href} className={cn(ROW, "min-h-12 gap-3 max-[19rem]:flex-nowrap")}>
        {icon}
        <span className={cn(ONE_LINE, "min-w-0 flex-1 text-sm font-semibold text-fin-fg")}>
          {label}
          {detail && <span className="font-medium text-fin-muted"> · {detail}</span>}
        </span>
        <ChevronRight className="size-4 shrink-0 text-fin-muted" aria-hidden="true" />
      </Link>
    </li>
  );
}

/** What a row has room for on a desktop, each text under the one of the row above it. */
export interface WideRow {
  /** Takes the place of the short line under the title. */
  meta?: string;
  /** With their widths, such as "w-32". */
  columns: { key: string; text: string; width: string }[];
}

/**
 * One record: its icon, what it is with one short line under it, and an amount with one word under that. Everything else
 * is shown after opening it, or next to it on a desktop. Long texts are cut off here, never in what opens.
 */
export function ListRow({ lead, title, meta, metaTone = "quiet", value, note, noteTone = "quiet", wide, index = 0, selected, rowRef, href, onOpen }: {
  /** A `RowIcon` or a `ClientAvatar`. */
  lead?: ReactNode;
  title: string;
  meta?: string;
  metaTone?: Tone;
  value?: string;
  note?: string;
  noteTone?: Tone;
  wide?: WideRow;
  /** Its place in the list, for the order in which the rows come in. */
  index?: number;
  /** Shown next to the list right now. */
  selected?: boolean;
  /** For a list that moves its rows: see `useListFlip`. */
  rowRef?: Ref<HTMLLIElement>;
} & ({ href: string; onOpen?: undefined } | { href?: undefined; onOpen: () => void })) {
  const line = cn(ONE_LINE, "text-fin-meta font-medium", TONES[metaTone]);
  const content = (
    <>
      {lead}
      <span className="flex min-w-0 flex-1 flex-col gap-0.5 max-[19rem]:basis-full">
        <span className={cn(ONE_LINE, "text-fin-body font-semibold text-fin-fg")}>{title}</span>
        {meta && <span className={cn(line, wide && "lg:hidden")}>{meta}</span>}
        {wide?.meta && <span className={cn(line, "max-lg:hidden")}>{wide.meta}</span>}
      </span>
      {wide?.columns.map(({ key, text, width }) => (
        <span key={key} className={cn("shrink-0 truncate text-sm font-medium text-fin-subtle tabular-nums max-lg:hidden", width)}>
          {text}
        </span>
      ))}
      {(value || note || wide) && (
        <span className={cn("flex shrink-0 flex-col items-end gap-0.5 max-[19rem]:items-start", wide && "lg:min-w-28", !value && !note && "max-lg:hidden")}>
          {value && <span className="fin-num text-base whitespace-nowrap text-fin-fg">{value}</span>}
          {note && <span className={cn("text-fin-meta font-medium whitespace-nowrap", TONES[noteTone])}>{note}</span>}
        </span>
      )}
    </>
  );
  // Once it is in, a row has no entrance any more: the browser would start it again when the list gets another order.
  const [isIn, setIsIn] = useState(false);
  const className = cn(ROW, "gap-x-3", selected && "xl:bg-fin-raised");
  return (
    <li
      ref={rowRef}
      onAnimationEnd={(event) => event.target === event.currentTarget && setIsIn(true)}
      className={isIn ? undefined : "animate-cf-row"}
      style={isIn ? undefined : rowDelay(index)}
    >
      {href ? (
        <Link href={href} className={className}>
          {content}
        </Link>
      ) : (
        <button type="button" onClick={onOpen} aria-current={selected || undefined} className={className}>
          {content}
        </button>
      )}
    </li>
  );
}
