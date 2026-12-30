"use client";

import { ChevronDown } from "lucide-react";
import {
  createContext,
  type ReactNode,
  useCallback,
  useContext,
  useEffect,
  useEffectEvent,
  useId,
  useLayoutEffect,
  useMemo,
  useState,
} from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import type { Look } from "./hues";
import { RowIcon } from "./icon-tile";
import { INSET_FOCUS, ONE_LINE, ROW_TONE } from "./styles";

const ReportContext = createContext<((field: string, wrong: boolean) => void) | null>(null);

/** Tells the folded section around a field that the field is wrong, so the section opens before the field gets the focus. */
export function useReportWrong(field: string, wrong: boolean) {
  const report = useContext(ReportContext);
  useLayoutEffect(() => {
    if (!wrong) return;
    report?.(field, true);
    return () => report?.(field, false);
  }, [report, field, wrong]);
}

type DisclosureHeader =
  | {
      label: ReactNode;
      look?: Look;
      /** What is filled in now, short enough for one line. */
      value?: ReactNode;
      /** Something in here needs a look; said in words next to the label. */
      attention?: string;
      header?: undefined;
    }
  /** A header of its own, for what does not fit on one line. */
  | { header: (open: boolean) => ReactNode; label?: undefined; look?: undefined; value?: undefined; attention?: undefined };

/**
 * Fields that are rarely changed, folded away with their value in view. Put a few in a `GROUP`. Stays mounted while
 * folded, and opens by itself for as long as a field in it is wrong.
 */
export function Disclosure({ label, look, value, attention, header, open: chosen, onToggle, children }: DisclosureHeader & {
  /** Only when the page decides what is open, such as one line of an invoice at a time. */
  open?: boolean;
  onToggle?: (open: boolean) => void;
  children: ReactNode;
}) {
  const id = useId();
  const [own, setOwn] = useState(false);
  const [wrong, setWrong] = useState<ReadonlySet<string>>(new Set());
  const report = useCallback((field: string, isWrong: boolean) => {
    setWrong((current) => {
      const next = new Set(current);
      if (isWrong) next.add(field);
      else next.delete(field);
      return next;
    });
    // It stays open after the mistake is put right: a section must not fold while someone types in it.
    if (isWrong) setOwn(true);
  }, []);
  const outer = useContext(ReportContext);
  const provided = useMemo(
    () => (field: string, isWrong: boolean) => {
      report(field, isWrong);
      outer?.(field, isWrong);
    },
    [report, outer],
  );
  const isWrong = wrong.size > 0;
  const open = (chosen ?? own) || isWrong;
  const tellOpened = useEffectEvent(() => onToggle?.(true));
  useEffect(() => {
    if (isWrong) tellOpened();
  }, [isWrong]);

  function toggle() {
    if (onToggle) onToggle(!open);
    else setOwn(!open);
  }

  return (
    <div className={ROW_TONE}>
      <button
        type="button"
        aria-expanded={open}
        aria-controls={id}
        onClick={toggle}
        className={cn("flex min-h-14 w-full cursor-pointer items-center gap-x-3 gap-y-0.5 max-[19rem]:flex-wrap px-4 py-2.5 text-left transition-colors hover:bg-fin-raised", INSET_FOCUS)}
      >
        {header ? (
          header(open)
        ) : (
          <>
            {look && <RowIcon {...look} />}
            <span className="shrink-0 text-sm font-semibold text-fin-fg">{label}</span>
            <span className={cn(ONE_LINE, "min-w-0 flex-1 text-right text-sm max-[19rem]:order-last max-[19rem]:basis-full max-[19rem]:text-left", attention ? "font-medium text-fin-danger" : "text-fin-muted")}>
              {attention ?? (!open && (value || t("cashflow.notFilledIn")))}
            </span>
          </>
        )}
        <ChevronDown className={cn("ml-auto size-4 shrink-0 text-fin-muted transition-transform duration-450 ease-fin-pop", open && "rotate-180")} aria-hidden="true" />
      </button>
      <div id={id} data-section hidden={!open} className="animate-cf-row px-4 pt-1 pb-4">
        <ReportContext value={provided}>{children}</ReportContext>
      </div>
    </div>
  );
}
