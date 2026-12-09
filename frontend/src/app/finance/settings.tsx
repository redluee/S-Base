"use client";

import { useState } from "react";
import { t } from "@/lib/lang";
import type { SettingsProps } from "./screen-types";
import { BudgetSetting } from "./budget-setting";
import { ImportCard } from "./import-card";
import { WipeSheet } from "./wipe-sheet";
import { Action, ScreenTitle, cx } from "./ui";

export function Settings({
  data,
  subscriptions,
  refresh,
  refreshData,
  refreshReport,
  invalidateTransactions,
  toast,
  wipe,
}: SettingsProps) {
  const [dangerOpen, setDangerOpen] = useState(false);
  const [wipeOpen, setWipeOpen] = useState(false);
  return (
    <section aria-label={t("finance.settings")} className="mx-auto flex w-full max-w-[720px] flex-col gap-3.5">
      <ScreenTitle className="mb-1.5">{t("finance.settings")}</ScreenTitle>
      <BudgetSetting
        budgetCents={data.monthlyBudgetCents}
        subscriptionMonthlyCents={subscriptions.monthlyCents}
        refreshData={refreshData}
        refreshReport={refreshReport}
        toast={toast}
      />
      <ImportCard
        data={data}
        refresh={() => {
          invalidateTransactions();
          return refresh();
        }}
        toast={toast}
      />
      <div className="overflow-hidden rounded-fin-card bg-fin-surface">
        <button
          type="button"
          aria-expanded={dangerOpen}
          aria-controls="fin-danger-panel"
          onClick={() => setDangerOpen(!dangerOpen)}
          className="fin-focus flex w-full cursor-pointer items-center justify-between gap-3 rounded-fin-card px-5 py-[18px] text-left text-fin-fg"
        >
          <span className="flex flex-col gap-0.5">
            <span className="text-[17px] font-semibold">{t("finance.settings.danger.title")}</span>
            <span className="text-sm text-fin-muted">{t("finance.settings.danger.caption")}</span>
          </span>
          <svg
            viewBox="0 0 24 24"
            aria-hidden="true"
            className={cx(
              "size-[18px] shrink-0 fill-none stroke-fin-muted stroke-[2.5] [stroke-linecap:round] [stroke-linejoin:round] transition-transform duration-460 ease-fin-pop",
              dangerOpen && "rotate-180",
            )}
          >
            <polyline points="6,9 12,15 18,9" />
          </svg>
        </button>
        {dangerOpen && (
          <div id="fin-danger-panel" className="flex animate-fin-rise flex-col gap-3.5 px-5 pb-5">
            <p className="text-sm leading-[1.45] text-fin-subtle">{t("finance.settings.danger.help")}</p>
            <Action
              variant="destructive"
              size="sm"
              aria-haspopup="dialog"
              className="self-start"
              onClick={() => setWipeOpen(true)}
            >
              {t("finance.settings.danger.open")}
            </Action>
          </div>
        )}
      </div>
      <WipeSheet
        open={wipeOpen}
        onClose={() => setWipeOpen(false)}
        onWiped={() => setDangerOpen(false)}
        counts={{
          accounts: data.accounts.length,
          balances: data.observations.length,
          subscriptions: subscriptions.entries.length,
        }}
        wipe={wipe}
      />
    </section>
  );
}
