import { ArrowRight, Check } from "lucide-react";
import Link from "next/link";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { CARD, ROW_FOCUS } from "../styles";

/** What a first invoice needs, in the order that saves the most typing. */
export function FirstSteps({ hasTradeName, hasClient }: { hasTradeName: boolean; hasClient: boolean }) {
  const steps = [
    { label: "cashflow.step.tradeName", text: "cashflow.step.tradeNameText", href: "/cashflow/trade-names?new=1", done: hasTradeName },
    { label: "cashflow.step.client", text: "cashflow.step.clientText", href: "/cashflow/clients?new=1", done: hasClient },
    { label: "cashflow.step.invoice", text: "cashflow.step.invoiceText", href: "/cashflow/invoices/new", done: false },
  ];
  return (
    <section aria-labelledby="first-steps" className={cn(CARD, "mx-auto max-w-xl overflow-hidden")}>
      <div className="px-4 pt-4 pb-3 sm:px-5">
        <h2 id="first-steps" className="text-base font-medium text-foreground">
          {t("cashflow.welcomeTitle")}
        </h2>
        <p className="mt-1 text-sm text-muted-foreground">{t("cashflow.welcomeText")}</p>
      </div>
      <ol className="divide-y divide-border border-t border-border">
        {steps.map(({ label, text, href, done }, index) => {
          const content = (
            <>
              <span
                aria-hidden="true"
                className="flex size-7 shrink-0 items-center justify-center rounded-full bg-secondary text-sm font-medium text-foreground"
              >
                {done ? <Check className="size-4 text-brand" /> : index + 1}
              </span>
              <span className="min-w-0 flex-1">
                <span className={cn("block font-medium", done ? "text-muted-foreground" : "text-foreground")}>{t(label)}</span>
                <span className="block text-muted-foreground">{done ? t("cashflow.step.done") : t(text)}</span>
              </span>
            </>
          );
          return (
            <li key={href} className="text-sm">
              {done ? (
                <div className="flex items-center gap-3 px-4 py-3 sm:px-5">{content}</div>
              ) : (
                <Link href={href} className={cn("flex items-center gap-3 px-4 py-3 transition-colors hover:bg-secondary/40 sm:px-5", ROW_FOCUS)}>
                  {content}
                  <ArrowRight className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
                </Link>
              )}
            </li>
          );
        })}
      </ol>
    </section>
  );
}
