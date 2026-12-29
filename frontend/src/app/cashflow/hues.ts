import type { InvoiceLineType, InvoiceStatus } from "@backend/shared/cashflow";
import {
  AppWindow,
  Armchair,
  BadgePercent,
  Briefcase,
  Building2,
  Car,
  CircleAlert,
  CircleCheckBig,
  Clock,
  FileText,
  FolderOpen,
  Hourglass,
  Laptop,
  LayoutDashboard,
  type LucideIcon,
  Megaphone,
  Package,
  PencilLine,
  Percent,
  ReceiptEuro,
  ShieldCheck,
  Tag,
  TrainFront,
  Users,
} from "lucide-react";

/**
 * The colours of cashflow, all from the account colours of finance. They are for icons, tiles and marks, never for text.
 * Orange and blue of that set are left out: next to the green they look as if they belong to another module.
 */
export type Hue = "green" | "lime" | "yellow" | "pink" | "violet" | "cyan" | "sand" | "grey" | "danger";

/** An icon on a tint of its own colour. */
export const TINT: Record<Hue, string> = {
  green: "bg-fin-acct-green/16 text-fin-acct-green",
  lime: "bg-fin-acct-lime/16 text-fin-acct-lime",
  yellow: "bg-fin-acct-yellow/16 text-fin-acct-yellow",
  pink: "bg-fin-acct-pink/18 text-fin-acct-pink",
  violet: "bg-fin-acct-violet/20 text-fin-acct-violet",
  cyan: "bg-fin-acct-cyan/16 text-fin-acct-cyan",
  sand: "bg-fin-transfer/16 text-fin-transfer",
  grey: "bg-fin-raised text-fin-seg",
  danger: "bg-fin-danger/18 text-fin-danger",
};

/** Only the icon in its colour, for next to a word. */
export const INK: Record<Hue, string> = {
  green: "text-fin-acct-green",
  lime: "text-fin-acct-lime",
  yellow: "text-fin-acct-yellow",
  pink: "text-fin-acct-pink",
  violet: "text-fin-acct-violet",
  cyan: "text-fin-acct-cyan",
  sand: "text-fin-transfer",
  grey: "text-fin-seg",
  danger: "text-fin-danger",
};

/** The colour itself, for a bar or what is chosen, with ink that can be read on it. */
export const SOLID: Record<Hue, string> = {
  green: "bg-fin-acct-green text-fin-accent-ink",
  lime: "bg-fin-acct-lime text-fin-bg",
  yellow: "bg-fin-acct-yellow text-fin-bg",
  pink: "bg-fin-acct-pink text-fin-bg",
  violet: "bg-fin-acct-violet text-fin-bg",
  cyan: "bg-fin-acct-cyan text-fin-bg",
  sand: "bg-fin-transfer text-fin-bg",
  grey: "bg-fin-seg text-fin-bg",
  danger: "bg-fin-danger text-fin-danger-ink",
};

/** The band with the figures of a page, on a tint of the colour of its section: the one coloured surface it has. */
export const BAND = {
  invoices: "bg-fin-budget",
  expenses: "bg-fin-acct-violet/12",
  clients: "bg-fin-acct-pink/10",
} as const;

export interface Look {
  icon: LucideIcon;
  hue: Hue;
}

export const SECTIONS = {
  overview: { icon: LayoutDashboard, hue: "lime" },
  invoices: { icon: FileText, hue: "green" },
  expenses: { icon: ReceiptEuro, hue: "violet" },
  clients: { icon: Users, hue: "pink" },
  projects: { icon: FolderOpen, hue: "cyan" },
  business: { icon: Building2, hue: "sand" },
} satisfies Record<string, Look>;

export const STATUS_LOOKS: Record<InvoiceStatus, Look> = {
  draft: { icon: PencilLine, hue: "cyan" },
  sent: { icon: Hourglass, hue: "yellow" },
  overdue: { icon: CircleAlert, hue: "danger" },
  paid: { icon: CircleCheckBig, hue: "green" },
};

export const KOR_LOOK: Look = { icon: BadgePercent, hue: "lime" };

/** What is charged on an invoice. */
export const LINE_LOOKS: Record<InvoiceLineType, Look> = {
  hours: { icon: Clock, hue: "violet" },
  service: { icon: Briefcase, hue: "cyan" },
  travel_costs: { icon: Car, hue: "lime" },
  discount: { icon: Percent, hue: "pink" },
};

const CATEGORY_LOOKS: Record<string, Look> = {
  "Software & Abonnementen": { icon: AppWindow, hue: "violet" },
  "Hardware & Apparatuur": { icon: Laptop, hue: "cyan" },
  "Kantoor & Werkplek": { icon: Armchair, hue: "yellow" },
  Reiskosten: { icon: TrainFront, hue: "lime" },
  "Marketing & Verkoop": { icon: Megaphone, hue: "pink" },
  "Administratie & Verzekeringen": { icon: ShieldCheck, hue: "sand" },
  Overig: { icon: Package, hue: "grey" },
};
const OWN_HUES: Hue[] = ["pink", "yellow", "violet", "cyan", "lime", "sand"];

/**
 * The look of every category that is in use. One that was made up by the user gets a colour that none of the others has,
 * for as long as there are any left.
 */
export function categoryLooks(categories: string[]): (category: string) => Look {
  const taken = categories.flatMap((category) => CATEGORY_LOOKS[category]?.hue ?? []);
  const free = OWN_HUES.filter((hue) => !taken.includes(hue));
  const hues = free.length > 0 ? free : OWN_HUES;
  const own = categories.filter((category) => !CATEGORY_LOOKS[category]).sort();
  return (category) => CATEGORY_LOOKS[category] ?? { icon: Tag, hue: hues[Math.max(own.indexOf(category), 0) % hues.length] };
}

const CLIENT_HUES: Hue[] = ["pink", "cyan", "yellow", "violet", "lime", "sand"];

/** A client keeps its colour, wherever it is in the list. */
export const clientHue = (id: number): Hue => CLIENT_HUES[id % CLIENT_HUES.length];

/** "BK" for "Bakkerij De Korenbloem": the first letters of the first and the last word that count. */
export function initials(name: string): string {
  const words = name.split(/[^\p{L}\p{N}]+/u).filter(Boolean);
  const telling = words.filter((word) => /^[\p{Lu}\p{N}]/u.test(word) && !/^(de|het|een|en|van)$/i.test(word));
  const [first = "?", ...others] = telling.length > 0 ? telling : words;
  const last = others.at(-1);
  return (first[0] + (last?.[0] ?? "")).toUpperCase();
}
