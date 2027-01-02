"use client";

import { useState } from "react";
import { t } from "@/lib/lang";
import { RATING_VALUES, ratingWordKey } from "./library-format";
import { cx } from "./ui";
import { mergePress, usePress } from "@/components/motion/use-press";

const delays = ["delay-0", "delay-[40ms]", "delay-[80ms]", "delay-[120ms]", "delay-[160ms]"];

/** "Gezien? Geef een cijfer": five shapes; hovering or focusing previews the rating, a tap saves it. */
export function OnboardingRating({ disabled, onRate }: { disabled: boolean; onRate: (rating: number) => void }) {
  const [preview, setPreview] = useState<number | null>(null);
  return (
    <div className="flex flex-col gap-3 rounded-mov-group bg-mov-raised p-4">
      <div className="flex items-baseline justify-between gap-3">
        <span className="mov-eyebrow-sm text-mov-muted">{t("movies.onboarding.rate")}</span>
        <span aria-live="polite" className="text-sm font-semibold text-mov-art-amber">
          {preview ? t(ratingWordKey(preview, "")) : ""}
        </span>
      </div>
      <div
        role="group"
        aria-label={t("movies.rating.group")}
        className="flex justify-between"
        onPointerLeave={() => setPreview(null)}
      >
        {RATING_VALUES.map((rating) => (
          <RatingShape
            key={rating}
            rating={rating}
            lit={preview !== null && rating <= preview}
            disabled={disabled}
            onPreview={setPreview}
            onRate={onRate}
          />
        ))}
      </div>
    </div>
  );
}

function RatingShape({
  rating,
  lit,
  disabled,
  onPreview,
  onRate,
}: {
  rating: number;
  lit: boolean;
  disabled: boolean;
  onPreview: (rating: number | null) => void;
  onRate: (rating: number) => void;
}) {
  const press = usePress(disabled);
  return (
    <button
      type="button"
      disabled={disabled}
      aria-label={t("movies.rating.value", { n: String(rating), word: t(ratingWordKey(rating, "")) })}
      onClick={() => onRate(rating)}
      onPointerEnter={() => onPreview(rating)}
      onFocus={() => onPreview(rating)}
      {...mergePress(press, { onBlur: () => onPreview(null) })}
      className="mov-press mov-focus flex size-14 cursor-pointer items-center justify-center rounded-full bg-mov-surface disabled:cursor-wait disabled:opacity-60"
    >
      <span
        aria-hidden="true"
        className={cx(
          "block rounded-full bg-mov-art-amber transition-all duration-500 ease-mov-pop",
          delays[rating - 1],
          lit ? "size-10 opacity-100" : "size-5 opacity-40 light:opacity-70",
        )}
      />
    </button>
  );
}
