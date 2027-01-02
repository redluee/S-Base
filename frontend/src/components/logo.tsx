/** The mark of S-Base in the accent colour. The same drawing as public/logo.svg. */
export function Logo({ width, className }: { width: number; className?: string }) {
  return (
    <svg
      viewBox="0 80 256 96"
      width={width}
      height={Math.round((width * 96) / 256)}
      className={className ?? "text-brand"}
      fill="currentColor"
      aria-hidden="true"
    >
      <path
        fillRule="evenodd"
        d="M26 128 A34 34 0 1 0 94 128 A34 34 0 1 0 26 128 Z M45 128 A15 15 0 1 0 75 128 A15 15 0 1 0 45 128 Z"
      />
      <path d="M162 128 A34 34 0 1 0 230 128 A34 34 0 1 0 162 128 Z" />
      <rect x="93" y="120" width="102" height="16" />
    </svg>
  );
}
