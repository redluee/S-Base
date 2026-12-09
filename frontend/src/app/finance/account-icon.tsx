import { financeAccountAppearance, type FinanceAccountColor, type FinanceAccountIcon } from "@backend/shared/finance";
import { cx } from "./ui";

export const accountShapePaths: Record<FinanceAccountIcon, readonly [back: string, front: string]> = {
  piggy: [
    "M13 5c-5 0-9 3-9 7.5 0 2.2 1 4 2.5 5.2V21h3v-2.2a11 11 0 0 1 4 0V21h3v-2.7c1.5-1.3 3-2.8 3.4-4.3H22v-4h-1.7C19.4 7.1 16.6 5 13 5ZM12 0.4a2.2 2.2 0 1 0 .001 0Z",
    "M13 5c-5 0-9 3-9 7.5 0 2.2 1 4 2.5 5.2V21h3v-2.2a11 11 0 0 1 4 0V21h3v-2.7c1.5-1.3 3-2.8 3.4-4.3H22v-4h-1.7C19.4 7.1 16.6 5 13 5ZM17 9a1.2 1.2 0 1 0 .001 0ZM9.5 7.2h5v1.8h-5Z",
  ],
  cap: ["M12 3L23 8.5L12 14L1 8.5Z", "M6 11.5v4.5c0 1.7 2.7 3 6 3s6-1.3 6-3v-4.5l-6 3ZM20 9.5h1.6v6.5H20Z"],
  coin: ["M12 2a10 10 0 1 0 .001 0Z", "M12 2a10 10 0 1 0 .001 0ZM12 4.6a7.4 7.4 0 1 1-.001 0ZM10.8 7.5h2.4v9h-2.4Z"],
  note: ["M2 6h20v12H2Z", "M12 9a3 3 0 1 0 .001 0ZM4.5 8.5h3v2h-3ZM16.5 13.5h3v2h-3Z"],
  invoice: [
    "M5 2h14v20l-2.33-1.5L14.33 22 12 20.5 9.67 22l-2.34-1.5L5 22Z",
    "M8 6.5h8v2H8ZM8 10.5h8v2H8ZM8 14.5h5v2H8Z",
  ],
  hand: [
    "M5 14h6.5c1.4 0 2.5 1 2.5 2.3h4.3l2.9-1.7c.9-.5 2 .1 2 1.1 0 .4-.2.8-.5 1.1L18 21H5Z",
    "M1 13h4v9H1ZM14 3a3.5 3.5 0 1 0 .001 0Z",
  ],
  wallet: [
    "M2 7h18a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2Z",
    "M2 7V6a3 3 0 0 1 3-3h11v4ZM15.5 11H22v5h-6.5a2.5 2.5 0 0 1 0-5Z",
  ],
  card: ["M2 5h20v14H2Z", "M2 8h20v3H2ZM5 14h5v2H5Z"],
  house: ["M12 2L22 10.5V22H2V10.5Z", "M12 2L22 10.5V22H2V10.5ZM9.5 14h5v8h-5Z"],
  case: ["M2 7h20v13H2Z", "M8 7V4.5A1.5 1.5 0 0 1 9.5 3h5A1.5 1.5 0 0 1 16 4.5V7h-2V5h-4v2ZM2 12h20v2H2Z"],
};

/** Back/front fill opacities. The ghost is a faint watermark: its front path repeats the body, so the two stack. */
export const accountIconTones = {
  solid: [0.45, 1],
  ghost: [0.04, 0.07],
} as const;

export type AccountIconTone = keyof typeof accountIconTones;

/** `text-*` class per account colour (tokens `--color-fin-acct-*` in finance.css). Paint with `currentColor`. */
export const accountColorClass: Record<FinanceAccountColor, string> = {
  green: "text-fin-acct-green",
  lime: "text-fin-acct-lime",
  yellow: "text-fin-acct-yellow",
  orange: "text-fin-acct-orange",
  pink: "text-fin-acct-pink",
  violet: "text-fin-acct-violet",
  blue: "text-fin-acct-blue",
  cyan: "text-fin-acct-cyan",
};

export function AccountIcon({
  icon,
  color,
  type = "current",
  size = 24,
  tone = "solid",
  className = "shrink-0",
}: {
  icon?: FinanceAccountIcon | null;
  color?: FinanceAccountColor | null;
  type?: string;
  size?: number;
  tone?: AccountIconTone;
  className?: string;
}) {
  const appearance = financeAccountAppearance({ icon, color, type });
  const [back, front] = accountShapePaths[appearance.icon];
  const [backOpacity, frontOpacity] = accountIconTones[tone];
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" className={cx(accountColorClass[appearance.color], className)}>
      <path d={back} fill="currentColor" fillOpacity={backOpacity} fillRule="evenodd" />
      <path d={front} fill="currentColor" fillOpacity={frontOpacity} fillRule="evenodd" />
    </svg>
  );
}
