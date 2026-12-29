"use client";

import { Ellipsis } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { type ComponentType, type CSSProperties, useState } from "react";
import { useBottomGap } from "@/components/motion/use-bottom-gap";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { InfoWindow } from "./form-window";
import { SECTIONS } from "./hues";
import { IconTile } from "./icon-tile";
import { FOCUS, GROUP, PRESS, ROW } from "./styles";

const MAIN = [
  { href: "/cashflow", label: "cashflow.nav.overview", look: SECTIONS.overview },
  { href: "/cashflow/invoices", label: "cashflow.nav.invoices", look: SECTIONS.invoices },
  { href: "/cashflow/expenses", label: "cashflow.nav.expenses", look: SECTIONS.expenses },
  { href: "/cashflow/clients", label: "cashflow.nav.clients", look: SECTIONS.clients },
];
/** Visited now and then: behind "Meer" on a phone, next to the others where there is room. */
const MORE = [
  { href: "/cashflow/projects", label: "cashflow.nav.projects", look: SECTIONS.projects },
  { href: "/cashflow/trade-names", label: "cashflow.nav.business", hint: "cashflow.nav.businessHint", look: SECTIONS.business },
];
const LINKS = [...MAIN, ...MORE];

const CELL =
  "cf-press relative z-10 flex h-[54px] min-w-0 cursor-pointer flex-col items-center justify-center gap-[3px] rounded-full";
const tone = (active: boolean) => (active ? "text-fin-accent-ink" : "text-fin-subtle hover:text-fin-fg");

function useCurrent() {
  const pathname = usePathname();
  return { pathname, current: LINKS.findIndex(({ href }) => (href === "/cashflow" ? pathname === href : pathname.startsWith(href))) };
}

function Cell({ icon: Icon, label }: { icon: ComponentType<{ className?: string; strokeWidth?: number }>; label: string }) {
  return (
    <>
      <Icon className="size-[20px]" strokeWidth={2.2} aria-hidden="true" />
      <span className="text-fin-nav font-semibold whitespace-nowrap">{t(label)}</span>
    </>
  );
}

/** All pages of cashflow next to the one that is open. For a desktop; below that there is the floating pill. */
export function CashflowSidebar() {
  const { current } = useCurrent();
  return (
    <nav
      aria-label={t("cashflow.nav.label")}
      className="sticky top-25 hidden w-60 shrink-0 self-start rounded-fin-card bg-fin-surface p-3 lg:block"
    >
      <div className="relative">
        <div
          aria-hidden="true"
          style={{ translate: `0 ${current * 100}%` }}
          className="absolute inset-x-0 top-0 h-13 py-0.5 transition-[translate] duration-560 ease-fin-slide"
        >
          <div className="h-full rounded-fin-tile bg-fin-raised" />
        </div>
        <ul>
          {LINKS.map(({ href, label, look }, index) => (
            <li key={href} className="py-0.5">
              <Link
                href={href}
                aria-current={index === current ? "page" : undefined}
                className={cn(
                  "group relative flex h-12 items-center gap-3 rounded-fin-tile px-2.5 text-sm font-semibold",
                  index === current ? "text-fin-strong" : "text-fin-subtle hover:text-fin-fg",
                  PRESS,
                  FOCUS,
                )}
              >
                <IconTile {...look} size="sm" solid={index === current} className="transition-[scale,background-color,color] duration-300 ease-fin-pop group-hover:scale-110" />
                {t(label)}
              </Link>
            </li>
          ))}
        </ul>
      </div>
    </nav>
  );
}

/** The floating navigation of finance, with the pages of cashflow. Not on the invoice form, which has its own bar there. */
export function CashflowNav() {
  const { pathname, current } = useCurrent();
  const gap = useBottomGap(pathname);
  const [more, setMore] = useState(false);
  if (pathname === "/cashflow/invoices/new") return null;

  const inMore = current >= MAIN.length;
  return (
    <>
      <nav
        aria-label={t("cashflow.nav.label")}
        style={{ "--cell": Math.min(current, MAIN.length), "--cell-wide": current, ...(gap && { translate: `0 ${-gap}px` }) } as CSSProperties}
        className="pointer-events-none fixed inset-x-0 bottom-[calc(16px+env(safe-area-inset-bottom))] z-40 flex justify-center px-2 min-[22.5rem]:px-4 lg:hidden"
      >
        <div className="pointer-events-auto relative grid w-full max-w-[480px] grid-cols-5 rounded-full bg-fin-glass p-1.5 shadow-fin-nav backdrop-blur-[14px] sm:max-w-[600px] sm:grid-cols-6">
          <div
            aria-hidden="true"
            className="absolute inset-y-1.5 left-1.5 w-[calc((100%-12px)/5)] translate-x-[calc(var(--cell)*100%)] rounded-[18px] bg-fin-accent transition-transform duration-560 ease-fin-slide sm:w-[calc((100%-12px)/6)] sm:translate-x-[calc(var(--cell-wide)*100%)]"
          />
          {LINKS.map(({ href, label, look }, index) => (
            <Link
              key={href}
              href={href}
              aria-current={index === current ? "page" : undefined}
              className={cn(CELL, FOCUS, tone(index === current), index >= MAIN.length && "max-sm:hidden")}
            >
              <Cell icon={look.icon} label={label} />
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
            {MORE.map(({ href, label, hint, look }) => (
              <li key={href}>
                <Link href={href} aria-current={pathname.startsWith(href) ? "page" : undefined} onClick={() => setMore(false)} className={cn(ROW, "gap-x-3")}>
                  <IconTile {...look} />
                  <span className="flex flex-col gap-0.5">
                    <span className="text-fin-body font-semibold text-fin-fg">{t(label)}</span>
                    {hint && <span className="text-fin-meta font-medium text-fin-muted">{t(hint)}</span>}
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        </InfoWindow>
      )}
    </>
  );
}
