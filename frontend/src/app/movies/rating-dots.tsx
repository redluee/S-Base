import { t } from "@/lib/lang";
import { RATING_VALUES } from "./library-format";
import { cx } from "./ui";

/** Five amber dots for a 1–5 rating, or the "Geen cijfer" chip. */
export function RatingDots({ rating }: { rating: number | null }) {
  if (rating === null) {
    return (
      <span className="rounded-full bg-mov-raised px-2 py-[5px] text-[10px] leading-none font-semibold tracking-[0.1em] text-mov-muted uppercase">
        {t("movies.gezien.noRating")}
      </span>
    );
  }
  return (
    <span role="img" aria-label={t("movies.gezien.ratedLabel", { n: String(rating) })} className="flex gap-1">
      {RATING_VALUES.map((value) => (
        <span
          key={value}
          className={cx("size-2.5 rounded-full", value <= rating ? "bg-mov-art-amber" : "bg-mov-art-amber/25")}
        />
      ))}
    </span>
  );
}
