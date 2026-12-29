"use client";

import { useRef, useState, type ReactNode } from "react";
import type { FinanceAccount } from "@backend/types/finance";
import {
  FINANCE_ACCOUNT_NAME_MAX_LENGTH,
  financeAccountAppearance,
  financeAccountColors,
  financeAccountIcons,
  type FinanceAccountColor,
  type FinanceAccountIcon,
} from "@backend/shared/finance";
import { financeApi } from "@/lib/api/finance";
import { t } from "@/lib/lang";
import { AccountIcon, accountColorClass, accountShapePaths } from "./account-icon";
import { usePop } from "./account-pop";
import { Sheet } from "./sheet";
import { Action, Notice, cx, errorText, fieldLabelClass, inputClass } from "./ui";
import { usePress } from "@/components/motion/use-press";

/** Name, shape and colour editor for one account (design: the "icon" sheet). */
export function AccountEditorSheet({
  account,
  open,
  onClose,
  refresh,
  toast,
}: {
  account: FinanceAccount;
  open: boolean;
  onClose: () => void;
  refresh: () => Promise<void>;
  toast: (message: string) => void;
}) {
  const [name, setName] = useState(account.name);
  const [icon, setIcon] = useState<FinanceAccountIcon | null>(account.icon ?? null);
  const [color, setColor] = useState<FinanceAccountColor | null>(account.color ?? null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const preview = useRef<SVGSVGElement>(null);
  const shown = financeAccountAppearance({ icon, color, type: account.type });
  const tint = accountColorClass[shown.color];
  const trimmed = name.trim();
  const original = account.originalName ?? null;
  usePop(preview, `${shown.icon}-${shown.color}`, 0.7, 480, "cubic-bezier(0.34, 1.9, 0.64, 1)");

  async function save() {
    if (!trimmed || busy) return;
    const renamed = trimmed !== account.name;
    if (!renamed && icon === (account.icon ?? null) && color === (account.color ?? null)) {
      onClose();
      return;
    }
    setBusy(true);
    setError("");
    try {
      await financeApi.setAccountAppearance(account.id, { name: trimmed, icon, color });
    } catch (failure) {
      setError(errorText(failure));
      setBusy(false);
      return;
    }
    await refresh().catch(() => undefined);
    setBusy(false);
    onClose();
    toast(t(renamed ? "finance.accounts.renamed" : "finance.accounts.saved", { name: trimmed }));
  }

  return (
    <Sheet
      open={open}
      onClose={() => {
        if (!busy) onClose();
      }}
      title={t("finance.accounts.editTitle", { name: account.name })}
      caption={t("finance.accounts.editCaption")}
      icon={
        <svg viewBox="0 0 24 24" aria-hidden="true" className={tint}>
          <path d={accountShapePaths[shown.icon][1]} fill="currentColor" fillRule="evenodd" />
        </svg>
      }
    >
      <form
        className="flex flex-col gap-[18px]"
        onSubmit={(event) => {
          event.preventDefault();
          void save();
        }}
      >
        <div className="flex flex-col gap-1">
          <label className={fieldLabelClass}>
            {t("finance.accounts.name")}
            <input
              type="text"
              value={name}
              maxLength={FINANCE_ACCOUNT_NAME_MAX_LENGTH}
              disabled={busy}
              aria-invalid={!trimmed}
              onChange={(event) => setName(event.target.value)}
              className={cx(
                inputClass,
                "transition-shadow duration-200",
                trimmed ? "shadow-none" : "shadow-[inset_0_0_0_2px_color-mix(in_srgb,var(--color-fin-danger)_60%,transparent)]",
              )}
            />
          </label>
          {original && trimmed !== original && (
            <div className="flex min-h-11 items-center justify-between gap-3 text-fin-meta text-fin-muted">
              <span className="min-w-0 truncate">{t("finance.accounts.bankName", { name: original })}</span>
              <ResetButton disabled={busy} onReset={() => setName(original)} label={t("finance.accounts.resetName")} />
            </div>
          )}
        </div>
        <div className="flex size-24 items-center justify-center self-center rounded-fin-sheet bg-fin-raised">
          <svg ref={preview} width={52} height={52} viewBox="0 0 24 24" aria-hidden="true" className={tint}>
            <path d={accountShapePaths[shown.icon][0]} fill="currentColor" fillOpacity={0.45} fillRule="evenodd" />
            <path d={accountShapePaths[shown.icon][1]} fill="currentColor" fillRule="evenodd" />
          </svg>
        </div>
        <div className="flex flex-col gap-2">
          <OptionHeading label={t("finance.accountShape")}>
            {icon !== null && (
              <ResetButton disabled={busy} onReset={() => setIcon(null)} label={t("finance.accounts.resetShape")} />
            )}
          </OptionHeading>
          <div role="group" aria-label={t("finance.accountShape")} className="grid grid-cols-5 gap-2">
            {financeAccountIcons.map((option) => (
              <ShapeOption
                key={option}
                icon={option}
                color={shown.color}
                type={account.type}
                selected={shown.icon === option}
                disabled={busy}
                onPick={() => setIcon(option)}
              />
            ))}
          </div>
        </div>
        <div className="flex flex-col gap-2">
          <OptionHeading label={t("finance.accountColor")}>
            {color !== null && (
              <ResetButton disabled={busy} onReset={() => setColor(null)} label={t("finance.accounts.resetColor")} />
            )}
          </OptionHeading>
          <div role="group" aria-label={t("finance.accountColor")} className="grid grid-cols-[repeat(auto-fill,44px)] gap-3">
            {financeAccountColors.map((option) => (
              <ColorOption
                key={option}
                color={option}
                selected={shown.color === option}
                disabled={busy}
                onPick={() => setColor(option)}
              />
            ))}
          </div>
        </div>
        {error && <Notice error>{error}</Notice>}
        <Action type="submit" size="lg" disabled={!trimmed || busy} className="w-full">
          {t(busy ? "finance.accounts.saving" : "finance.accounts.done")}
        </Action>
      </form>
    </Sheet>
  );
}

function OptionHeading({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex min-h-11 items-center justify-between gap-3">
      <span className="fin-eyebrow-sm text-fin-muted" aria-hidden="true">
        {label}
      </span>
      {children}
    </div>
  );
}

/** Small "Standaard" text button that resets one field to its default. */
function ResetButton({ label, disabled, onReset }: { label: string; disabled: boolean; onReset: () => void }) {
  const press = usePress(disabled);
  return (
    <button
      type="button"
      aria-label={label}
      disabled={disabled}
      onClick={onReset}
      {...press}
      className="fin-press fin-focus -mr-2 inline-flex min-h-11 shrink-0 cursor-pointer items-center rounded-full px-2 text-fin-meta font-semibold text-fin-accent disabled:cursor-not-allowed disabled:opacity-40"
    >
      {t("finance.accounts.default")}
    </button>
  );
}

function ShapeOption({
  icon,
  color,
  type,
  selected,
  disabled,
  onPick,
}: {
  icon: FinanceAccountIcon;
  color: FinanceAccountColor;
  type: string;
  selected: boolean;
  disabled: boolean;
  onPick: () => void;
}) {
  const press = usePress(disabled);
  return (
    <button
      type="button"
      aria-label={t(`finance.shape.${icon}`)}
      title={t(`finance.shape.${icon}`)}
      aria-pressed={selected}
      disabled={disabled}
      onClick={onPick}
      {...press}
      className={cx(
        "fin-press fin-focus flex aspect-square min-h-11 cursor-pointer items-center justify-center rounded-fin-tile bg-fin-raised disabled:cursor-not-allowed",
        selected ? "shadow-[inset_0_0_0_2px_var(--color-fin-accent)]" : "shadow-none",
      )}
    >
      <AccountIcon icon={icon} color={color} type={type} size={24} />
    </button>
  );
}

function ColorOption({
  color,
  selected,
  disabled,
  onPick,
}: {
  color: FinanceAccountColor;
  selected: boolean;
  disabled: boolean;
  onPick: () => void;
}) {
  const press = usePress(disabled);
  return (
    <button
      type="button"
      aria-label={t(`finance.color.${color}`)}
      title={t(`finance.color.${color}`)}
      aria-pressed={selected}
      disabled={disabled}
      onClick={onPick}
      {...press}
      className={cx(
        "fin-press fin-focus size-11 cursor-pointer rounded-full bg-current disabled:cursor-not-allowed",
        accountColorClass[color],
        selected ? "shadow-[inset_0_0_0_3px_var(--color-fin-sheet),0_0_0_2px_currentColor]" : "shadow-none",
      )}
    />
  );
}
