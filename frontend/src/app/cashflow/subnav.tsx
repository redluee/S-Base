"use client";

import { Building2, FileText, FolderOpen, LayoutDashboard, Receipt, Users } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { FOCUS } from "./styles";

const LINKS = [
  { href: "/cashflow", label: "cashflow.nav.overview", icon: LayoutDashboard },
  { href: "/cashflow/invoices", label: "cashflow.nav.invoices", icon: FileText },
  { href: "/cashflow/expenses", label: "cashflow.nav.expenses", icon: Receipt },
  { href: "/cashflow/projects", label: "cashflow.nav.projects", icon: FolderOpen },
  { href: "/cashflow/clients", label: "cashflow.nav.clients", icon: Users },
  { href: "/cashflow/trade-names", label: "cashflow.nav.tradeNames", icon: Building2 },
];

/**
 * Three columns on a phone: six labels do not fit on one line there, and a page that is out of view is not found.
 * The last column is as wide as "Handelsnamen" needs.
 */
export function CashflowSubnav() {
  const pathname = usePathname();
  return (
    <nav
      aria-label={t("cashflow.nav.label")}
      className="grid grid-cols-[1fr_1fr_auto] gap-x-1 border-b border-border px-2 py-1 sm:flex sm:items-center sm:gap-1 sm:px-6 sm:py-2"
    >
      {LINKS.map(({ href, label, icon: Icon }) => {
        const active = href === "/cashflow" ? pathname === href : pathname.startsWith(href);
        return (
          <Link
            key={href}
            href={href}
            aria-current={active ? "page" : undefined}
            className={cn(
              "flex min-h-11 items-center justify-center gap-1.5 rounded-lg px-1.5 text-[0.8125rem] font-medium whitespace-nowrap transition-colors sm:min-h-9 sm:px-3 pointer-coarse:min-h-11",
              FOCUS,
              active ? "bg-secondary text-foreground" : "text-muted-foreground hover:bg-secondary/50 hover:text-foreground",
            )}
          >
            <Icon className={cn("size-4 max-[22rem]:hidden", active && "text-brand")} aria-hidden="true" />
            {t(label)}
          </Link>
        );
      })}
    </nav>
  );
}
