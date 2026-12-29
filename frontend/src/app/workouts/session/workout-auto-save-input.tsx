"use client";

import React, { useState, useEffect } from "react";
import { cn } from "@/lib/utils";
import { Input } from "@/components/ui/input";
import { parseDecimal, parseInteger, sanitizeDecimalInput, sanitizeIntegerInput } from "@/app/workouts/number-input";
import { formatClockInput, parseClock } from "@/app/workouts/duration";
import { useClockField } from "@/app/workouts/use-clock-field";
import type { InputKind } from "@/app/workouts/session/workout-exercise-card-utils";

interface AutoSaveInputProps
  extends Omit<React.ComponentProps<typeof Input>, "value" | "onChange" | "type" | "inputMode"> {
  kind: InputKind;
  value: string;
  onSave: (val: string) => void;
}

function sameInputValue(kind: InputKind, a: string, b: string): boolean {
  if (kind === "decimal") return parseDecimal(a) === parseDecimal(b);
  if (kind === "integer") return parseInteger(a) === parseInteger(b);
  if (kind === "time") return parseClock(a) === parseClock(b);
  return a.trim() === b.trim();
}

export function AutoSaveInput({ kind, value, onSave, className, ...props }: AutoSaveInputProps) {
  const [{ localValue, edited }, setDraft] = useState({ localValue: value, edited: false });
  const clock = useClockField();

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setDraft({ localValue: value, edited: false });
  }, [value]);

  const handleBlur = () => {
    if (kind === "time" && !edited) {
      setDraft({ localValue: value, edited: false });
      return;
    }
    if (edited || !sameInputValue(kind, localValue, value)) {
      onSave(localValue);
      setDraft({ localValue, edited: false });
    }
  };

  const handleFocus = (e: React.FocusEvent<HTMLInputElement>) => {
    props.onFocus?.(e);
    if (kind !== "time") return;
    if (!edited) setDraft({ localValue: formatClockInput(parseClock(localValue)) || "00:00", edited: false });
    clock.open(e.currentTarget);
  };

  const handleClick = (e: React.MouseEvent<HTMLInputElement>) => {
    props.onClick?.(e);
    if (kind === "time") clock.click(e.currentTarget);
  };

  const handleKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Enter") {
      e.currentTarget.blur();
    }
  };

  const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const raw = e.target.value;
    const sanitized = kind === "decimal" ? sanitizeDecimalInput(raw)
      : kind === "integer" ? sanitizeIntegerInput(raw)
        : clock.type(raw, localValue);
    setDraft({ localValue: sanitized, edited: true });
  };

  return (
    <Input
      {...props}
      className={cn(className, edited && "text-foreground not-italic font-semibold")}
      type="text"
      inputMode={kind === "decimal" ? "decimal" : "numeric"}
      enterKeyHint="done"
      autoComplete="off"
      value={localValue}
      onChange={handleChange}
      onFocus={handleFocus}
      onClick={handleClick}
      onBlur={handleBlur}
      onKeyDown={handleKeyDown}
    />
  );
}
