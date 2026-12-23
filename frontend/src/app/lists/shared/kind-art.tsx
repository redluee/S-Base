import type { ListKind } from "@backend/shared/lists";

const common = { viewBox: "0 0 96 72", fill: "none", "aria-hidden": true, className: "h-[72px] w-24" } as const;

function Wishlist() {
  return (
    <svg {...common}>
      <rect x="22" y="34" width="52" height="30" rx="5" fill="currentColor" fillOpacity="0.18" stroke="currentColor" strokeWidth="2" />
      <rect x="18" y="26" width="60" height="12" rx="4" fill="currentColor" fillOpacity="0.3" stroke="currentColor" strokeWidth="2" />
      <path d="M48 26v38" stroke="currentColor" strokeWidth="2.5" />
      <path d="M48 26c-4-12-16-12-16-5 0 5 9 5 16 5Zm0 0c4-12 16-12 16-5 0 5-9 5-16 5Z" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" />
      <path d="M82 12l1.6 3.4 3.4 1.6-3.4 1.6L82 22l-1.6-3.4L77 17l3.4-1.6L82 12Z" fill="currentColor" />
      <circle cx="12" cy="30" r="2" fill="currentColor" fillOpacity="0.6" />
    </svg>
  );
}

function Checklist() {
  return (
    <svg {...common}>
      <rect x="24" y="8" width="48" height="58" rx="6" fill="currentColor" fillOpacity="0.14" stroke="currentColor" strokeWidth="2" />
      <rect x="38" y="4" width="20" height="9" rx="3" fill="currentColor" fillOpacity="0.35" stroke="currentColor" strokeWidth="2" />
      <path d="M32 26l3 3 5-6M32 40l3 3 5-6" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" />
      <circle cx="36" cy="55" r="4" stroke="currentColor" strokeWidth="2" />
      <path d="M46 26h18M46 40h18M46 55h12" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" />
    </svg>
  );
}

function Collection() {
  return (
    <svg {...common}>
      <rect x="30" y="8" width="46" height="40" rx="6" transform="rotate(8 53 28)" fill="currentColor" fillOpacity="0.12" stroke="currentColor" strokeOpacity="0.5" strokeWidth="2" />
      <rect x="22" y="14" width="46" height="40" rx="6" transform="rotate(-6 45 34)" fill="currentColor" fillOpacity="0.2" stroke="currentColor" strokeWidth="2" />
      <path d="M33 30c0-4 2-6 5-6M45 30c0-4 2-6 5-6" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" />
      <path d="M33 31.5a3 3 0 1 0 0 .1M45 31.5a3 3 0 1 0 0 .1" fill="currentColor" stroke="currentColor" strokeWidth="2" />
      <path d="M32 46h22M32 52h14" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" />
    </svg>
  );
}

export function KindArt({ kind }: { kind: ListKind }) {
  if (kind === "wishlist") return <Wishlist />;
  if (kind === "checklist") return <Checklist />;
  return <Collection />;
}
