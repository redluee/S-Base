"use client";

import { useEffect, useRef, useState } from "react";
import { cn } from "@/lib/utils";
import { priceInputValue } from "../shared/price";

interface Props {
  value: number | null;
  label: string;
  placeholder?: string;
  invalid?: boolean;
  onCommit: (text: string) => void;
  className?: string;
}

export function PriceInput({ value, label, placeholder = "0,00", invalid = false, onCommit, className }: Props) {
  const [draft, setDraft] = useState(priceInputValue(value));
  const focused = useRef(false);

  useEffect(() => {
    if (!focused.current) setDraft(priceInputValue(value));
  }, [value]);

  return (
    <label className={cn("flex min-w-0 flex-col gap-1 text-xs text-muted-foreground", className)}>
      {label}
      <span
        className={cn(
          "flex min-h-11 items-center gap-1 rounded-lg bg-foreground/[0.06] px-3 text-sm text-foreground focus-within:outline-2 focus-within:outline-brand",
          invalid && "ring-1 ring-destructive",
        )}
      >
        <span aria-hidden="true" className="text-muted-foreground">
          €
        </span>
        <input
          type="text"
          inputMode="decimal"
          value={draft}
          placeholder={placeholder}
          aria-label={label}
          aria-invalid={invalid}
          autoComplete="off"
          onFocus={() => (focused.current = true)}
          onChange={(e) => setDraft(e.target.value)}
          onBlur={() => {
            focused.current = false;
            onCommit(draft);
          }}
          onKeyDown={(e) => {
            if (e.key !== "Enter") return;
            e.preventDefault();
            e.currentTarget.blur();
          }}
          className="min-w-0 flex-1 bg-transparent tabular-nums outline-none placeholder:text-muted-foreground/60 light:placeholder:text-muted-foreground"
        />
      </span>
    </label>
  );
}
