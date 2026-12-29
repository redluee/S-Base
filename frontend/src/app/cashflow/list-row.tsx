import Link from "next/link";
import type { ReactNode } from "react";
import { cn } from "@/lib/utils";
import { GROUP, ONE_LINE, ROW, SECTION_TITLE } from "./styles";

/** Only what needs attention gets a colour. */
export type Tone = "quiet" | "danger";
const TONES: Record<Tone, string> = { quiet: "text-fin-muted", danger: "text-fin-danger" };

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

/**
 * One record: what it is with one short line under it, and an amount with one word under that. Everything else is shown
 * after opening it. Long texts are cut off here, never in what opens.
 */
export function ListRow({ title, meta, metaTone = "quiet", value, note, noteTone = "quiet", href, onOpen }: {
  title: string;
  meta?: string;
  metaTone?: Tone;
  value?: string;
  note?: string;
  noteTone?: Tone;
} & ({ href: string; onOpen?: undefined } | { href?: undefined; onOpen: () => void })) {
  const content = (
    <>
      <span className="flex min-w-0 flex-1 flex-col gap-0.5 max-[19rem]:basis-full">
        <span className={cn(ONE_LINE, "text-fin-body font-semibold text-fin-fg")}>{title}</span>
        {meta && <span className={cn(ONE_LINE, "text-fin-meta font-medium", TONES[metaTone])}>{meta}</span>}
      </span>
      {(value || note) && (
        <span className="flex shrink-0 flex-col items-end gap-0.5 max-[19rem]:items-start">
          {value && <span className="fin-num text-base whitespace-nowrap text-fin-fg">{value}</span>}
          {note && <span className={cn("text-fin-meta font-medium whitespace-nowrap", TONES[noteTone])}>{note}</span>}
        </span>
      )}
    </>
  );
  return (
    <li>
      {href ? (
        <Link href={href} className={ROW}>
          {content}
        </Link>
      ) : (
        <button type="button" onClick={onOpen} className={ROW}>
          {content}
        </button>
      )}
    </li>
  );
}
