"use client";

import { useState } from "react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";

const RATINGS = Array.from({ length: 10 }, (_, i) => i + 1);

/** Ten buttons; pressing the current rating again removes it. */
export function RatingPicker({ value, onChange }: { value: number | null; onChange: (rating: number | null) => void }) {
  const [hovered, setHovered] = useState<number | null>(null);
  const shown = hovered ?? value;

  return (
    <div
      role="group"
      aria-label={t("Rating")}
      className="grid grid-cols-5 gap-1.5 sm:flex"
      onMouseLeave={() => setHovered(null)}
    >
      {RATINGS.map((rating) => (
        <button
          key={rating}
          type="button"
          aria-pressed={value === rating}
          aria-label={t("recipes.rate", { rating: String(rating) })}
          onClick={() => {
            setHovered(null);
            onChange(value === rating ? null : rating);
          }}
          onMouseEnter={() => setHovered(rating)}
          className={cn(
            "h-11 rounded-lg text-xs font-bold transition-[transform,background-color,color] duration-150 active:scale-[0.96] focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand sm:size-8",
            shown !== null && rating <= shown
              ? "bg-brand text-zinc-900"
              : "bg-zinc-800 text-zinc-300 hover:bg-zinc-700",
          )}
        >
          {rating}
        </button>
      ))}
    </div>
  );
}
