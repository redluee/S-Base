"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { Minus, Plus } from "lucide-react";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import { formatMoney } from "./lib/finance-format";
import {
  budgetInputText,
  budgetMonthlyTotal,
  createDebouncer,
  type Debouncer,
  parseBudgetInput,
  stepBudget,
} from "./lib/finance-settings";
import { RoundButton, errorText, panel } from "./ui";

const SAVE_DELAY_MS = 800;

function parsedOr(text: string, fallback: number | null): number | null {
  try {
    return parseBudgetInput(text);
  } catch {
    return fallback;
  }
}

/**
 * Monthly budget card: −/+ €50 around a numeric input. Saves after a short pause, on blur and on Enter;
 * a pending save is flushed when the card unmounts (tab switch), the page is hidden or unloaded.
 */
export function BudgetSetting({
  budgetCents,
  subscriptionMonthlyCents,
  refreshData,
  refreshReport,
  toast,
}: {
  budgetCents: number | null;
  subscriptionMonthlyCents: number;
  refreshData: () => Promise<void>;
  refreshReport: () => Promise<void>;
  toast: (message: string) => void;
}) {
  const [text, setText] = useState(() => budgetInputText(budgetCents));
  const [synced, setSynced] = useState(budgetCents);
  const [dirty, setDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const saveRef = useRef<(value: string) => Promise<void>>(async () => {});
  const debouncer = useRef<Debouncer<string> | null>(null);

  if (budgetCents !== synced) {
    setSynced(budgetCents);
    if (!dirty) setText(budgetInputText(budgetCents));
  }

  const save = useCallback(async (value: string) => {
    debouncer.current?.cancel();
    let cents: number | null;
    try {
      cents = parseBudgetInput(value);
    } catch (failure) {
      setError(errorText(failure));
      return;
    }
    setError("");
    if (cents === budgetCents) {
      if (!debouncer.current?.pending()) setDirty(false);
      return;
    }
    setSaving(true);
    try {
      await financeApi.setMonthlyBudget(cents);
      if (!debouncer.current?.pending()) setDirty(false);
      toast(cents === null ? t("finance.settings.budget.cleared") : t("finance.settings.budget.savedTo", { amount: formatMoney(cents) }));
      await Promise.all([refreshData(), refreshReport()]).catch(() => {});
    } catch (failure) {
      setError(errorText(failure));
    } finally {
      setSaving(false);
    }
  }, [budgetCents, refreshData, refreshReport, toast]);

  useEffect(() => {
    saveRef.current = save;
  }, [save]);

  useEffect(() => {
    const pending = createDebouncer<string>((value) => void saveRef.current(value), SAVE_DELAY_MS);
    debouncer.current = pending;
    const flush = () => pending.flush();
    const onVisibility = () => {
      if (document.visibilityState === "hidden") flush();
    };
    document.addEventListener("visibilitychange", onVisibility);
    window.addEventListener("pagehide", flush);
    return () => {
      document.removeEventListener("visibilitychange", onVisibility);
      window.removeEventListener("pagehide", flush);
      flush();
      debouncer.current = null;
    };
  }, []);

  function edit(next: string) {
    setText(next);
    setDirty(true);
    setError("");
    debouncer.current?.schedule(next);
  }

  function step(direction: 1 | -1) {
    edit(budgetInputText(stepBudget(parsedOr(text, budgetCents), direction)));
  }

  const total = budgetMonthlyTotal(parsedOr(text, budgetCents), subscriptionMonthlyCents);

  return (
    <section aria-labelledby="fin-budget-title" className={`${panel} flex flex-col gap-4`}>
      <div className="flex flex-col gap-1">
        <h3 id="fin-budget-title" className="text-[17px] font-semibold text-fin-fg">
          {t("finance.settings.budget.title")}
        </h3>
        <p className="text-sm leading-[1.45] text-fin-muted">
          {t("finance.settings.budget.help", { amount: formatMoney(subscriptionMonthlyCents) })}
        </p>
      </div>
      <div className="flex items-center gap-2.5">
        <RoundButton label={t("finance.settings.budget.lower")} size="lg" tone="raised" onClick={() => step(-1)}>
          <Minus className="size-[18px]" strokeWidth={3} aria-hidden="true" />
        </RoundButton>
        <input
          type="text"
          inputMode="decimal"
          autoComplete="off"
          aria-label={t("finance.settings.budget.input")}
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? "fin-budget-error" : undefined}
          placeholder={t("finance.settings.budget.none")}
          value={text}
          onChange={(event) => edit(event.target.value)}
          onBlur={() => {
            if (dirty) void save(text);
          }}
          onKeyDown={(event) => {
            if (event.key === "Enter") {
              event.preventDefault();
              void save(text);
            }
          }}
          className="fin-focus fin-num h-14 w-full min-w-0 flex-1 rounded-fin-tile border-0 bg-fin-bg px-3 text-center large-field text-[26px] text-fin-strong [color-scheme:dark] placeholder:font-fin-sans placeholder:text-fin-body placeholder:font-semibold placeholder:text-fin-muted"
        />
        <RoundButton label={t("finance.settings.budget.raise")} size="lg" tone="raised" onClick={() => step(1)}>
          <Plus className="size-[18px]" strokeWidth={3} aria-hidden="true" />
        </RoundButton>
      </div>
      {total !== null && (
        <p className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-0.5 border-t border-fin-divider pt-3 text-fin-meta">
          <span className="text-fin-muted">{t("finance.settings.budget.total")}</span>
          <span className="fin-num text-fin-fg">{formatMoney(total)}</span>
        </p>
      )}
      <p aria-live="polite" className="sr-only">
        {saving ? t("finance.settings.budget.saving") : ""}
      </p>
      {error && (
        <p id="fin-budget-error" role="alert" className="text-sm text-fin-danger">
          {error}
        </p>
      )}
    </section>
  );
}
