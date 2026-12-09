"use client";

import { useId, useState, type CSSProperties } from "react";
import type { FinancePeriod } from "@backend/types/finance";
import { t } from "@/lib/lang";
import { FINANCE_CUSTOM_PERIOD_MIN_DAYS } from "@backend/shared/finance";
import {
  customRange,
  customRangeError,
  financePeriodModes,
  periodLabel,
  stepBounds,
  stepPeriod,
  type FinancePeriodSelection,
} from "./lib/finance-period";
import { Segmented } from "./segmented";
import { RoundButton, cx, inputClass } from "./ui";

/**
 * Shared period control for Overview and Activity: mode segmented control (Maand/Jaar/Alles/Aangepast),
 * then a stepper (month/year), the full range label (all) or two day inputs (custom).
 * Custom ranges are validated inline (at least FINANCE_CUSTOM_PERIOD_MIN_DAYS inclusive days, not after today);
 * only valid ranges reach `onChange`, so the shell never requests an invalid period.
 */
export function PeriodSelector({
  value,
  onChange,
  today,
  earliest,
  disabled = false,
}: {
  value: FinancePeriodSelection;
  onChange: (next: FinancePeriodSelection) => void;
  today: string;
  /** Earliest data date (YYYY-MM-DD); bounds the stepper and the custom inputs. */
  earliest: string;
  disabled?: boolean;
}) {
  const [motion, setMotion] = useState<{ mode: number; step: number; dir: 1 | -1 }>({ mode: 0, step: 0, dir: 1 });
  const bounds = stepBounds(value, today, earliest);
  const label = periodLabel(value, earliest, t("finance.period.today"));
  const isMonth = value.period === "month";
  const [draft, setDraft] = useState(() => customRange(value));
  const errorId = useId();
  const rangeError = customRangeError(draft.from, draft.to, today);

  function pickMode(period: FinancePeriod) {
    setMotion((current) => ({ ...current, mode: current.mode + 1 }));
    onChange({ ...value, period });
  }
  function step(delta: 1 | -1) {
    if (delta < 0 ? !bounds.prev : !bounds.next) return;
    setMotion((current) => ({ ...current, step: current.step + 1, dir: delta }));
    onChange(stepPeriod(value, delta));
  }
  function setDay(key: "from" | "to", day: string) {
    const next = { ...draft, [key]: day };
    setDraft(next);
    if (customRangeError(next.from, next.to, today) === null) onChange({ ...value, ...next });
  }

  return (
    <div className="flex flex-col gap-5">
      <Segmented
        label={t("finance.period")}
        value={value.period}
        disabled={disabled}
        onChange={pickMode}
        options={financePeriodModes.map((mode) => ({
          value: mode,
          label: t(`finance.period.${mode}`),
          fullLabel: mode === "custom" ? t("finance.period.customFull") : undefined,
        }))}
      />
      <div key={value.period} className={motion.mode > 0 ? "animate-fin-rise" : undefined}>
        {(value.period === "month" || value.period === "year") && (
          <div className="flex items-center gap-2">
            <RoundButton
              label={t(isMonth ? "finance.period.previousMonth" : "finance.period.previousYear")}
              disabled={disabled || !bounds.prev}
              onClick={() => step(-1)}
            >
              <Chevron points="15,5 8,12 15,19" />
            </RoundButton>
            <p aria-live="polite" className="flex-1 overflow-hidden text-center font-fin-display text-fin-step whitespace-nowrap text-fin-fg">
              <span
                key={label}
                style={{ "--fin-dir": motion.dir } as CSSProperties}
                className={cx("inline-block", motion.step > 0 && "animate-fin-swipe")}
              >
                {label}
              </span>
            </p>
            <RoundButton
              label={t(isMonth ? "finance.period.nextMonth" : "finance.period.nextYear")}
              disabled={disabled || !bounds.next}
              onClick={() => step(1)}
            >
              <Chevron points="9,5 16,12 9,19" />
            </RoundButton>
          </div>
        )}
        {value.period === "all" && (
          <p className="flex h-12 items-center justify-center font-fin-display text-fin-step text-fin-fg">{label}</p>
        )}
        {value.period === "custom" && (
          <div className="flex flex-col gap-2.5">
            <div className="grid grid-cols-2 gap-2">
              <DayInput
                label={t("finance.period.from")}
                value={draft.from}
                min={earliest}
                max={draft.to && draft.to <= today ? draft.to : today}
                invalid={rangeError !== null}
                errorId={errorId}
                disabled={disabled}
                onChange={(day) => setDay("from", day)}
              />
              <DayInput
                label={t("finance.period.to")}
                value={draft.to}
                min={draft.from || earliest}
                max={today}
                invalid={rangeError !== null}
                errorId={errorId}
                disabled={disabled}
                onChange={(day) => setDay("to", day)}
              />
            </div>
            {rangeError && (
              <p id={errorId} role="alert" className="text-sm leading-snug text-fin-danger">
                {t(rangeError, { minDays: String(FINANCE_CUSTOM_PERIOD_MIN_DAYS) })}
              </p>
            )}
          </div>
        )}
      </div>
    </div>
  );
}

function DayInput({
  label,
  value,
  min,
  max,
  invalid,
  errorId,
  disabled,
  onChange,
}: {
  label: string;
  value: string;
  min: string;
  max: string;
  invalid: boolean;
  errorId: string;
  disabled: boolean;
  onChange: (day: string) => void;
}) {
  return (
    <label className="fin-eyebrow flex min-w-0 flex-col gap-1.5 text-fin-muted">
      {label}
      <input
        type="date"
        value={value}
        min={min}
        max={max}
        required
        disabled={disabled}
        aria-invalid={invalid || undefined}
        aria-describedby={invalid ? errorId : undefined}
        onChange={(event) => onChange(event.target.value)}
        className={cx(inputClass, "rounded-fin-tile", invalid && "ring-1 ring-fin-danger/60")}
      />
    </label>
  );
}

function Chevron({ points }: { points: string }) {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={2.5} strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" className="size-[18px]">
      <polyline points={points} />
    </svg>
  );
}
