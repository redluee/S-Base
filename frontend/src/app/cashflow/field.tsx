"use client";

import { ChevronDown } from "lucide-react";
import { type ComponentProps, createContext, type ReactNode, useContext, useEffect, useId, useState } from "react";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { amountText, parseAmount } from "./cashflow-format";

const FieldContext = createContext<{
  invalid: boolean;
  describedBy?: string;
  /** Says what is wrong with a number that was typed. */
  onWrong?: (message?: string) => void;
}>({ invalid: false });

/** Labels the single control inside it. Put a second control next to the field, not in it. */
export function Field({
  label,
  optional = false,
  hint,
  error: givenError,
  className,
  hideLabel = false,
  children,
}: {
  label: ReactNode;
  optional?: boolean;
  hint?: ReactNode;
  error?: string;
  className?: string;
  hideLabel?: boolean | "lg";
  children: ReactNode;
}) {
  const id = useId();
  const [wrongNumber, setWrongNumber] = useState<string>();
  const error = wrongNumber ?? givenError;
  const describedBy = [error && `${id}-error`, hint && `${id}-hint`].filter(Boolean).join(" ") || undefined;
  return (
    <div className={cn("min-w-0 space-y-1.5", className)}>
      <label className="block space-y-1.5">
        <span
          className={cn(
            "block text-[0.8125rem] leading-snug font-medium text-muted-foreground",
            hideLabel === true && "sr-only",
            hideLabel === "lg" && "lg:sr-only",
          )}
        >
          {label}
          {optional && <span className="font-normal"> ({t("optioneel")})</span>}
        </span>
        <FieldContext value={{ invalid: Boolean(error), describedBy, onWrong: setWrongNumber }}>{children}</FieldContext>
      </label>
      {error && (
        <p id={`${id}-error`} role="alert" className="text-[0.8125rem] font-medium text-destructive">
          {error}
        </p>
      )}
      {hint && (
        <p id={`${id}-hint`} className="text-[0.8125rem] text-muted-foreground">
          {hint}
        </p>
      )}
    </div>
  );
}

function useFieldProps(invalid = false) {
  const field = useContext(FieldContext);
  return { "aria-invalid": field.invalid || invalid || undefined, "aria-describedby": field.describedBy };
}

/** 16px text on touch screens: with less, a phone zooms in on the field. A line as high as the field keeps the tail of a "g". */
export const CONTROL =
  "h-9 px-3 py-0 leading-9 placeholder:overflow-visible pointer-coarse:h-11 pointer-coarse:text-base pointer-coarse:leading-11";

export function TextInput({ className, ...props }: ComponentProps<typeof Input>) {
  return <Input {...useFieldProps()} {...props} className={cn(CONTROL, className)} />;
}

export function TextArea({ className, ...props }: ComponentProps<typeof Textarea>) {
  return <Textarea {...useFieldProps()} {...props} className={cn("px-3 pointer-coarse:text-base", className)} />;
}

/** The phone's own list to choose from, styled like the other fields. */
export function SelectInput({ className, children, ...props }: ComponentProps<"select">) {
  return (
    <span className={cn("relative block", className)}>
      <select
        {...useFieldProps()}
        {...props}
        className={cn(
          CONTROL,
          "w-full min-w-0 cursor-pointer appearance-none truncate rounded-lg border border-input bg-input/30 pr-9 text-base transition-colors outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 disabled:opacity-50 aria-invalid:border-destructive md:text-sm [&>option]:bg-popover [&>option]:text-popover-foreground",
        )}
      >
        {children}
      </select>
      <ChevronDown
        className="pointer-events-none absolute top-1/2 right-3 size-4 -translate-y-1/2 text-muted-foreground"
        aria-hidden="true"
      />
    </span>
  );
}

const readAmount = (text: string): number | "" => parseAmount(text) ?? "";
/** A minus on its own is the start of an amount below zero. */
const isUnreadable = (text: string) => !["", "-"].includes(text.trim()) && parseAmount(text) === null;

/** An amount with a decimal comma or point. Gives "" while the field is empty or not a number. */
export function AmountInput({
  value,
  onValue,
  check,
  kind = "money",
  unit,
  className,
  ...props
}: {
  value: number | "";
  onValue: (value: number | "") => void;
  /** Why a number that can be read is still not right. Said once the field is left. */
  check?: (value: number) => string | undefined;
  kind?: "money" | "quantity";
  unit?: string;
} & Omit<ComponentProps<typeof Input>, "value" | "onChange" | "type" | "inputMode">) {
  // What is being typed, for as long as it stands for the value. A price of zero is shown as an empty field.
  const [typed, setTyped] = useState<{ text: string; value: number | "" } | null>(null);
  const isTyping = typed !== null && typed.value === value;
  const text = isTyping ? typed.text : value === 0 && kind === "money" ? "" : amountText(value, kind);
  const unreadable = isUnreadable(text);
  const wrong = unreadable ? t("cashflow.notANumber") : value === "" ? undefined : check?.(value);
  const shownWrong = unreadable || !isTyping ? wrong : undefined;
  const { onWrong } = useContext(FieldContext);
  useEffect(() => {
    onWrong?.(shownWrong);
    return () => onWrong?.(undefined);
  }, [onWrong, shownWrong]);

  return (
    <span className="relative flex items-center">
      {kind === "money" && (
        <span className="pointer-events-none absolute left-3 text-sm text-muted-foreground" aria-hidden="true">
          €
        </span>
      )}
      <Input
        {...useFieldProps(Boolean(shownWrong))}
        {...props}
        data-wrong-number={wrong ? true : undefined}
        type="text"
        inputMode="decimal"
        autoComplete="off"
        value={text}
        onChange={(event) => {
          const amount = readAmount(event.target.value);
          setTyped({ text: event.target.value, value: amount });
          onValue(amount);
        }}
        onBlur={() => !unreadable && setTyped(null)}
        className={cn(CONTROL, "tabular-nums", kind === "money" && "pl-8", className)}
      />
      {unit && (
        <span className="pointer-events-none absolute right-3 text-[0.8125rem] text-muted-foreground" aria-hidden="true">
          {unit}
        </span>
      )}
    </span>
  );
}
