import { t } from "@/lib/lang";

/** Thin indeterminate bar for refreshes while data stays visible. */
export function FinanceProgress({ active }: { active: boolean }) {
  return (
    <>
      <span role="status" className="sr-only">{active ? t("finance.loading") : ""}</span>
      <span
        aria-hidden="true"
        className={`pointer-events-none absolute inset-x-0 -bottom-2 h-0.5 overflow-hidden rounded-full transition-opacity duration-300 ${active ? "opacity-100 delay-150" : "opacity-0"}`}
      >
        <span className="block h-full w-2/5 rounded-full bg-linear-to-r from-transparent via-fin-accent to-transparent motion-safe:animate-[finance-progress_1.1s_cubic-bezier(0.65,0,0.35,1)_infinite] motion-reduce:w-full motion-reduce:animate-pulse" />
      </span>
    </>
  );
}

const bone = "animate-pulse rounded-full bg-fin-surface";

/** First-load placeholder shaped like the Overview screen. */
export function FinanceSkeleton() {
  return (
    <div className="flex flex-wrap gap-7" aria-hidden="true">
      <div className="flex min-w-0 flex-[999_1_560px] flex-col gap-5">
        <div className="flex flex-col gap-2.5">
          <span className={`h-4 w-32 ${bone}`} />
          <span className={`h-[clamp(56px,7.5vw,104px)] w-4/5 max-w-[520px] rounded-fin-card ${bone}`} />
          <span className={`h-4 w-48 ${bone}`} />
        </div>
        <span className={`h-[52px] w-full ${bone}`} />
        <span className={`h-12 w-full ${bone}`} />
        <span className={`aspect-[5/4] max-h-[440px] w-full rounded-fin-card ${bone}`} />
      </div>
      <div className="grid min-w-0 flex-[1_1_360px] grid-cols-2 gap-3 self-end">
        <span className={`h-[124px] rounded-fin-card ${bone}`} />
        <span className={`h-[124px] rounded-fin-card ${bone}`} />
      </div>
    </div>
  );
}
