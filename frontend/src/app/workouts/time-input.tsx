"use client";

import React, { useState, useEffect } from "react";
import { Input } from "@/components/ui/input";
import { shiftClockDigits } from "@/app/workouts/duration";
import { cn } from "@/lib/utils";

interface TimeInputProps extends Omit<React.InputHTMLAttributes<HTMLInputElement>, 'value' | 'onChange'> {
  value: string;
  onChange: (value: string) => void;
}

export const TimeInput = React.forwardRef<HTMLInputElement, TimeInputProps>(
  ({ value, onChange, onFocus, className, ...props }, ref) => {
    const [displayValue, setDisplayValue] = useState(value);

    useEffect(() => {
      setDisplayValue(value);
    }, [value]);

    const handleChange = (e: React.ChangeEvent<HTMLInputElement>) => {
      const raw = e.target.value;
      
      if (!raw) {
        setDisplayValue("");
        onChange("");
        return;
      }

      let formatted = shiftClockDigits(raw);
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
          const input = e.currentTarget;
          requestAnimationFrame(() => input.setSelectionRange(input.value.length, input.value.length));
          onFocus?.(e);
        }}
        placeholder="00:00"
        className={cn("tabular-nums tracking-wider", className)}
      />
    );
  }
);
TimeInput.displayName = "TimeInput";
