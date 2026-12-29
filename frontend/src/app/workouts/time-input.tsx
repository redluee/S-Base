"use client";

import React, { useState, useEffect } from "react";
import { Input } from "@/components/ui/input";
import { useClockField } from "@/app/workouts/use-clock-field";
import { cn } from "@/lib/utils";

interface TimeInputProps extends Omit<React.InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'> {
  value: string;
  onChange: (value: string) => void;
}

export const TimeInput = React.forwardRef<HTMLInputElement, TimeInputProps>(
  ({ value, onChange, onFocus, onClick, className, ...props }, ref) => {
    const [displayValue, setDisplayValue] = useState(value);
    const clock = useClockField();

    useEffect(() => {
      setDisplayValue(value);
    }, [value]);

    const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
      const raw = e.target.value;
      let formatted = clock.type(raw, displayValue);

      if (!raw) {
        setDisplayValue("");
        onChange("");
        return;
      }

      if (formatted === "00:00" && raw.length < displayValue.length) formatted = "";

      setDisplayValue(formatted);
      onChange(formatted);
    };

    return (
      <Input
        {...props}
        ref={ref}
        type="text"
        inputMode="numeric"
        pattern="[0-9]*"
        value={displayValue}
        onChange={handleChange}
        onFocus={(e) => {
          clock.open(e.currentTarget);
          onFocus?.(e);
        }}
        onClick={(e) => {
          clock.click(e.currentTarget);
          onClick?.(e);
        }}
        placeholder="00:00"
        className={cn("tabular-nums tracking-wider", className)}
      />
    );
  }
);
TimeInput.displayName = "TimeInput";
