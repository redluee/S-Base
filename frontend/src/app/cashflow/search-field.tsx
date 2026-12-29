"use client";

import { Search, X } from "lucide-react";
import { useRef } from "react";
import { Input } from "@/components/ui/input";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { CONTROL } from "./field";
import { FOCUS } from "./styles";

export function SearchField({ value, onChange, label, className }: {
  value: string;
  onChange: (value: string) => void;
  label: string;
  className?: string;
}) {
  const input = useRef<HTMLInputElement>(null);
  return (
    <div role="search" className={cn("relative", className)}>
      <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
      <Input
        ref={input}
        type="text"
        inputMode="search"
        enterKeyHint="search"
        value={value}
        aria-label={label}
        placeholder={label}
        onChange={(event) => onChange(event.target.value)}
        onKeyDown={(event) => {
          if (event.key !== "Escape" || !value) return;
          event.stopPropagation();
          onChange("");
        }}
        className={cn(CONTROL, "pr-11 pl-9")}
      />
      {value && (
        <button
          type="button"
          aria-label={t("cashflow.clearSearch")}
          onClick={() => {
            onChange("");
            input.current?.focus();
          }}
          className={cn(
            "absolute top-1/2 right-0 flex h-full w-11 -translate-y-1/2 cursor-pointer items-center justify-center rounded-lg text-muted-foreground hover:text-foreground",
            FOCUS,
          )}
        >
          <X className="size-4" aria-hidden="true" />
        </button>
      )}
    </div>
  );
}
