"use client";

import { DEFAULT_VAT_RATE, KOR_LIMIT } from "@backend/shared/cashflow";
import { today } from "@backend/shared/dates";
import { ChevronRight, FileText, PencilLine } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useId, useState } from "react";
import { Button } from "@/components/ui/button";
import { Switch } from "@/components/ui/switch";
import { api, type CashflowKorStatus } from "@/lib/api";
import { keepPlace } from "@/lib/keep-place";
import { t } from "@/lib/lang";
import { useServerState } from "@/lib/use-server-state";
import { cn } from "@/lib/utils";
import { AnimatedEuro } from "../animated-euro";
import { formatCount, formatEuro, formatWhole } from "../cashflow-format";
import { Disclosure } from "../disclosure";
import { KOR_LOOK, SOLID } from "../hues";
import { IconTile, RowIcon } from "../icon-tile";
import { CARD, FOCUS, PRESS, SECONDARY_BUTTON, TEXT_BUTTON } from "../styles";
import { useToast } from "../toast";
import { type KorMeter, type KorState, korMeter, korState } from "./kor-meter";

const TEXTS: Record<KorState, { title: string; short: string; full: string }> = {
  on: { title: "cashflow.kor.isOn", short: "cashflow.kor.onShort", full: "cashflow.kor.onText" },
  ended: { title: "cashflow.kor.hasEnded", short: "cashflow.kor.endedShort", full: "cashflow.kor.endedText" },
  off: { title: "cashflow.kor.isOff", short: "cashflow.kor.offShort", full: "cashflow.kor.offText" },
};

/** Where the KOR of the business is set. */
export const KOR_PLACE = "/cashflow/trade-names#kor";

const currentYear = () => Number(today().slice(0, 4));

function Meter({ meter }: { meter: KorMeter }) {
  const { year, turnover, level, hue, distance, percentage } = meter;
  return (
    <div className="flex flex-col gap-2">
      <div className="flex flex-wrap items-baseline justify-between gap-x-3">
        <p className="fin-num text-fin-stat text-fin-strong">
          <AnimatedEuro amount={turnover} />
        </p>
        <p className="text-fin-meta font-medium text-fin-muted">{t("cashflow.kor.ofLimit", { limit: formatWhole(KOR_LIMIT), year: String(year) })}</p>
      </div>
      <div aria-hidden="true" className="h-3 overflow-hidden rounded-full bg-fin-raised">
        <div
          style={{ width: `${percentage}%` }}
          className={cn("h-full origin-left animate-cf-widen rounded-full transition-[width] duration-560 ease-fin-out", SOLID[hue])}
        />
      </div>
      <p className={cn("text-sm font-medium", level === "over" ? "text-fin-danger" : "text-fin-subtle")}>
        {t(level === "over" ? "cashflow.kor.aboveBy" : "cashflow.kor.leftOver", { amount: formatEuro(distance) })}
      </p>
    </div>
  );
}

/** On the overview: whether the KOR is used and how close its limit is. A press leads to where it is set. */
export function KorTile({ kor, className }: { kor: CashflowKorStatus; className?: string }) {
  const meter = korMeter(kor, currentYear());
  const texts = TEXTS[korState(kor)];
  return (
    <Link href={KOR_PLACE} className={cn(CARD, PRESS, FOCUS, "flex flex-col gap-4 p-4 hover:bg-fin-raised sm:p-5", className)}>
      <span className="flex items-center gap-3">
        <RowIcon icon={KOR_LOOK.icon} hue={kor.usesKor ? meter.hue : "sand"} />
        <span className="flex min-w-0 flex-1 flex-col">
          <span className="text-fin-body font-semibold text-fin-fg">{t(texts.title)}</span>
          <span className="text-fin-meta font-medium text-fin-muted">{kor.notice?.level === "over" ? formatCount("cashflow.kor.toCorrect", kor.notice.withoutVat.length) : t(texts.short, { rate: String(DEFAULT_VAT_RATE) })}</span>
        </span>
        <ChevronRight className="size-4 shrink-0 text-fin-muted" aria-hidden="true" />
      </span>
      {(kor.usesKor || kor.notice) && <Meter meter={meter} />}
    </Link>
  );
}

/** Whether this business uses the KOR. New invoices follow it; what was sent stays as it was. */
export function KorCard({ kor: known, onError }: { kor: CashflowKorStatus; onError: (error: unknown, fallback: string) => void }) {
  const router = useRouter();
  const toast = useToast();
  const [kor, setKor] = useServerState(known);
  const [busy, setBusy] = useState(false);
  const labelId = useId();
  const { usesKor, notice, differentDrafts, isActive } = kor;
  const meter = korMeter(kor, currentYear());
  const isOver = notice?.level === "over";
  const hue = usesKor ? meter.hue : "sand";

  async function save(run: () => Promise<CashflowKorStatus>, done: string) {
    const before = kor;
    setBusy(true);
    try {
      setKor(await run());
      toast(done);
      keepPlace();
      router.refresh();
    } catch (err) {
      setKor(before);
      onError(err, "cashflow.actionFailed");
    } finally {
      setBusy(false);
    }
  }

  function choose(next: boolean) {
    if (busy) return;
    // Whether it applies to new invoices depends on the limit too: the answer of the server has it.
    setKor({ ...kor, usesKor: next, isActive: next && meter.level !== "over", isChosen: true });
    void save(() => api.cashflow.kor.choose(next), t(next ? "cashflow.toast.korOn" : "cashflow.toast.korOff", { rate: String(DEFAULT_VAT_RATE) }));
  }

  return (
    <section id="kor" aria-labelledby={labelId} className={cn(CARD, "flex scroll-mt-25 flex-col overflow-hidden gap-5 p-4 sm:p-5")}>
      <div className="flex items-center gap-3">
        <IconTile icon={KOR_LOOK.icon} hue={hue} size="lg" />
        <div className="min-w-0 flex-1">
          <h2 id={labelId} className="font-fin-display text-fin-step text-fin-strong">
            {t("cashflow.kor.question")}
          </h2>
          <p className="text-fin-meta font-medium text-fin-muted">{t("cashflow.kor.inFull")}</p>
        </div>
        <Switch checked={usesKor} onCheckedChange={choose} aria-labelledby={labelId} className="h-8 w-14 [&>span]:size-7 aria-checked:[&>span]:translate-x-6" />
      </div>
      <p role="status" className="text-fin-body text-pretty text-fin-soft">
        {t(TEXTS[korState(kor)].full, { rate: String(DEFAULT_VAT_RATE) })}
      </p>
      {(usesKor || isOver) && <Meter meter={meter} />}
      {isOver && (
        <Link
          href={`/cashflow/invoices/${notice.withoutVat[0].id}`}
          className={cn("flex min-h-12 items-center gap-3 rounded-fin-field bg-fin-danger-bg px-3 text-sm font-semibold text-fin-danger-fg hover:bg-fin-danger-raised", PRESS, FOCUS)}
        >
          <FileText className="size-4 shrink-0 text-fin-danger" aria-hidden="true" />
          <span className="min-w-0 flex-1 py-2">
            {formatCount("cashflow.kor.withoutVat", notice.withoutVat.length, { number: notice.withoutVat[0].invoiceNumber })}
          </span>
          <ChevronRight className="size-4 shrink-0 text-fin-danger" aria-hidden="true" />
        </Link>
      )}
      {differentDrafts > 0 && (
        <div className="flex flex-wrap items-center gap-3">
          <RowIcon icon={PencilLine} hue="cyan" />
          <p className="min-w-0 flex-1 text-sm text-fin-soft">{formatCount(isActive ? "cashflow.kor.draftsWithVat" : "cashflow.kor.draftsWithoutVat", differentDrafts)}</p>
          <Button
            variant="outline"
            disabled={busy}
            onClick={() => void save(api.cashflow.kor.applyToDrafts, formatCount("cashflow.toast.korDrafts", differentDrafts))}
            className={cn(SECONDARY_BUTTON, "max-sm:w-full")}
          >
            {t(isActive ? "cashflow.kor.draftsToKor" : "cashflow.kor.draftsToVat")}
          </Button>
        </div>
      )}
      <div className="-mx-4 -mb-4 sm:-mx-5 sm:-mb-5">
        <Disclosure header={() => <span className="text-sm font-semibold text-fin-subtle sm:pl-1">{t("cashflow.kor.howItWorks")}</span>}>
          <div className="flex flex-col items-start gap-2 text-sm text-pretty text-fin-subtle sm:px-1">
            <p>{t("cashflow.kor.scope")}</p>
            <p>{t("cashflow.kor.counts")}</p>
            <p>{t(isOver ? "cashflow.kor.whatOver" : "cashflow.kor.whatNear")}</p>
            <Link href={`/cashflow/invoices?year=${meter.year}`} className={cn(TEXT_BUTTON, "-mb-2 -ml-3")}>
              {t("cashflow.kor.invoices", { year: String(meter.year) })}
              <ChevronRight className="size-4" aria-hidden="true" />
            </Link>
          </div>
        </Disclosure>
      </div>
    </section>
  );
}
