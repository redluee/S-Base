"use client";

import { Building2, Ellipsis, FileText, FolderOpen, LayoutDashboard, ReceiptEuro, Users } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { type CSSProperties, type ReactNode, useState } from "react";
import { useBottomGap } from "@/components/motion/use-bottom-gap";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { InfoWindow } from "./form-window";
import { FOCUS, GROUP, ROW } from "./styles";

const MAIN = [
  { href: "/cashflow", label: "cashflow.nav.overview", icon: LayoutDashboard },
  { href: "/cashflow/invoices", label: "cashflow.nav.invoices", icon: FileText },
  { href: "/cashflow/expenses", label: "cashflow.nav.expenses", icon: ReceiptEuro },
  { href: "/cashflow/clients", label: "cashflow.nav.clients", icon: Users },
];
/** Visited now and then: behind "Meer" on a phone, next to the others where there is room. */
const MORE = [
  { href: "/cashflow/projects", label: "cashflow.nav.projects", icon: FolderOpen },
  { href: "/cashflow/trade-names", label: "cashflow.nav.tradeNames", icon: Building2 },
];
const LINKS = [...MAIN, ...MORE];

const CELL =
  "relative z-10 flex h-[54px] min-w-0 cursor-pointer flex-col items-center justify-center gap-[3px] rounded-full transition-colors";
const tone = (active: boolean) => (active ? "text-fin-accent-ink" : "text-fin-subtle hover:text-fin-fg");

function Cell({ icon: Icon, label }: { icon: typeof Users; label: string }): ReactNode {
  return (
    <>
      <Icon className="size-[20px]" strokeWidth={2.2} aria-hidden="true" />
      <span className="text-fin-nav font-semibold whitespace-nowrap">{t(label)}</span>
    </>
  );
}

/** The floating navigation of finance, with the pages of cashflow. Not on the invoice form, which has its own bar there. */
export function CashflowNav() {
  const pathname = usePathname();
  const gap = useBottomGap(pathname);
  const [more, setMore] = useState(false);
  if (pathname === "/cashflow/invoices/new") return null;

  const current = LINKS.findIndex(({ href }) => (href === "/cashflow" ? pathname === href : pathname.startsWith(href)));
  const inMore = current >= MAIN.length;
  return (
    <>
      <nav
        aria-label={t("cashflow.nav.label")}
        style={{ "--cell": Math.min(current, MAIN.length), "--cell-wide": current, ...(gap && { translate: `0 ${-gap}px` }) } as CSSProperties}
        className="pointer-events-none fixed inset-x-0 bottom-[calc(16px+env(safe-area-inset-bottom))] z-40 flex justify-center px-2 min-[22.5rem]:px-4"
      >
        <div className="pointer-events-auto relative grid w-full max-w-[480px] grid-cols-5 rounded-full bg-fin-glass p-1.5 shadow-fin-nav backdrop-blur-[14px] sm:max-w-[600px] sm:grid-cols-6">
          <div
            aria-hidden="true"
            className="absolute inset-y-1.5 left-1.5 w-[calc((100%-12px)/5)] translate-x-[calc(var(--cell)*100%)] rounded-[18px] bg-fin-accent transition-transform duration-560 ease-fin-slide sm:w-[calc((100%-12px)/6)] sm:translate-x-[calc(var(--cell-wide)*100%)]"
          />
          {LINKS.map(({ href, label, icon }, index) => (
            <Link
              key={href}
              href={href}
              aria-current={index === current ? "page" : undefined}
              className={cn(CELL, FOCUS, tone(index === current), index >= MAIN.length && "max-sm:hidden")}
            >
              <Cell icon={icon} label={label} />
            </Link>
          ))}
          <button
            type="button"
            aria-haspopup="dialog"
            aria-current={inMore ? "true" : undefined}
            onClick={() => setMore(true)}
            className={cn(CELL, FOCUS, tone(inMore), "sm:hidden")}
          >
            <Cell icon={Ellipsis} label="cashflow.nav.more" />
          </button>
        </div>
      </nav>
      {more && (
        <InfoWindow title={t("cashflow.nav.more")} onClose={() => setMore(false)}>
          <ul className={GROUP}>
            {MORE.map(({ href, label, icon: Icon }) => (
              <li key={href}>
                <Link href={href} aria-current={pathname.startsWith(href) ? "page" : undefined} onClick={() => setMore(false)} className={ROW}>
                  <Icon className="size-5 text-fin-muted" aria-hidden="true" />
                  <span className="text-fin-body font-semibold text-fin-fg">{t(label)}</span>
                </Link>
              </li>
            ))}
          </ul>
        </InfoWindow>
      )}
    </>
  );
}
