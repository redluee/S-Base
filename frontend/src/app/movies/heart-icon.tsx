import { cx } from "./ui";

/** Heart glyph for favourites: a soft outline when off, solid when on. */
export function HeartIcon({ filled, className = "size-5" }: { filled: boolean; className?: string }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" className={cx("shrink-0", className)}>
      <path
        d="M12 20.5s-7.5-4.6-9.2-9.3C1.6 7.9 3.7 4.5 7.2 4.5c2 0 3.4 1.1 4.8 2.9 1.4-1.8 2.8-2.9 4.8-2.9 3.5 0 5.6 3.4 4.4 6.7-1.7 4.7-9.2 9.3-9.2 9.3z"
        fill="currentColor"
        opacity={filled ? 1 : 0.4}
        className="transition-opacity duration-300"
      />
    </svg>
  );
}
