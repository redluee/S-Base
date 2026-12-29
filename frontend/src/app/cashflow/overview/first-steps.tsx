"use client";

import { Check, ChevronRight } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useRef, useState } from "react";
import { keepPlace } from "@/lib/keep-place";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { KOR_PLACE } from "../business/kor-card";
import { catchFocus } from "../catch-focus";
import { ClientWindow } from "../clients/client-window";
import { KOR_LOOK, type Look, SECTIONS } from "../hues";
import { IconTile } from "../icon-tile";
import { GROUP, ROW, ROW_TONE } from "../styles";
import { useToast } from "../toast";
import { TradeNameWindow } from "../trade-names/trade-name-window";

const STEPS = [
  { step: "tradeName", label: "cashflow.step.tradeName", text: "cashflow.step.tradeNameText" },
  { step: "kor", label: "cashflow.step.kor", text: "cashflow.step.korText" },
  { step: "client", label: "cashflow.step.client", text: "cashflow.step.clientText" },
  { step: "invoice", label: "cashflow.step.invoice", text: "cashflow.step.invoiceText" },
] as const;
type Step = (typeof STEPS)[number]["step"];
const LOOKS: Record<Step, Look> = {
  tradeName: SECTIONS.business,
  kor: KOR_LOOK,
  client: SECTIONS.clients,
  invoice: SECTIONS.invoices,
};
/** The others open a window here. */
const PLACES: Partial<Record<Step, string>> = { kor: KOR_PLACE, invoice: "/cashflow/invoices/new" };

/** What a first invoice needs, in the order that saves the most typing. */
export function FirstSteps({ hasTradeName, hasKor, hasClient }: { hasTradeName: boolean; hasKor: boolean; hasClient: boolean }) {
  const router = useRouter();
  const toast = useToast();
  const list = useRef<HTMLOListElement>(null);
  const [adding, setAdding] = useState<Step | null>(null);
  /** Added just now, before the page knows. */
  const [added, setAdded] = useState<Step[]>([]);
  const isDone = (step: Step) => added.includes(step) || (step === "tradeName" && hasTradeName) || (step === "kor" && hasKor) || (step === "client" && hasClient);
  const next = STEPS.find(({ step }) => !isDone(step))?.step;

  function saved(step: Step, name: string) {
    setAdded((current) => [...current, step]);
    setAdding(null);
    keepPlace();
    router.refresh();
    toast(t("cashflow.toast.added", { name }));
    // The step that opened the window can no longer be pressed.
    catchFocus(() => list.current?.querySelector<HTMLElement>("a, button"));
  }

  return (
    <section aria-labelledby="first-steps" className="flex flex-col gap-4">
      <div className="flex flex-col gap-1 px-1">
        <h2 id="first-steps" className="font-fin-display text-fin-stat text-fin-strong text-balance">
          {t("cashflow.welcomeTitle")}
        </h2>
        <p className="text-fin-body text-pretty text-fin-subtle">{t("cashflow.welcomeText")}</p>
      </div>
      <ol ref={list} className={GROUP}>
        {STEPS.map(({ step, label, text }) => {
          const done = isDone(step);
          const content = (
            <>
              {done ? <IconTile key="done" icon={Check} hue="green" className="animate-cf-pop" /> : <IconTile {...LOOKS[step]} solid={step === next} />}
              <span className="flex min-w-0 flex-1 flex-col gap-0.5">
                <span className={cn("text-fin-body font-semibold", done ? "text-fin-muted" : "text-fin-fg")}>{t(label)}</span>
                <span className="text-fin-meta font-medium text-pretty text-fin-muted">{t(done ? "cashflow.step.done" : text)}</span>
              </span>
              {!done && <ChevronRight className="size-4 shrink-0 text-fin-muted" aria-hidden="true" />}
            </>
          );
          return (
            <li key={step}>
              {done ? (
                <div className={cn("flex min-h-16 items-center gap-4 px-4 py-3", ROW_TONE)}>{content}</div>
              ) : PLACES[step] ? (
                <Link href={PLACES[step]} className={ROW}>
                  {content}
                </Link>
              ) : (
                <button type="button" onClick={() => setAdding(step)} className={ROW}>
                  {content}
                </button>
              )}
            </li>
          );
        })}
      </ol>
      {adding === "tradeName" && (
        <TradeNameWindow onClose={() => setAdding(null)} onSaved={(tradeName) => saved("tradeName", tradeName.displayName)} />
      )}
      {adding === "client" && <ClientWindow onClose={() => setAdding(null)} onSaved={(client) => saved("client", client.name)} />}
    </section>
  );
}
