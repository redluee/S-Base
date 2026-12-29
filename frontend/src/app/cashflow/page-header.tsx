import { Plus } from "lucide-react";
import type { ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import { cn } from "@/lib/utils";
import { BackLink } from "./back-link";
import { PRIMARY_BUTTON } from "./styles";

/** For when what had the focus is gone, such as the row of a record that was deleted. */
export function focusPageTitle() {
  requestAnimationFrame(() => {
    if (document.activeElement && document.activeElement !== document.body) return;
    document.querySelector<HTMLElement>("main h1")?.focus({ preventScroll: true });
  });
}

/** The title of a page with, on the same line, what can be done there: at most one `AddButton` or two round buttons. */
export function PageHeader({ title, subtitle, back, children }: {
  title: string;
  /** One short line, such as the status of an invoice. */
  subtitle?: ReactNode;
  back?: { href: string; label: string };
  children?: ReactNode;
}) {
  return (
    <header className="flex flex-col gap-1">
      {back && <BackLink {...back} />}
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <h1 tabIndex={-1} className="font-fin-display text-fin-title text-balance text-fin-strong outline-none wrap-anywhere">
            {title}
          </h1>
          {subtitle && <div className="mt-1.5 text-sm font-medium text-fin-muted wrap-anywhere">{subtitle}</div>}
        </div>
        {children && <div className="flex shrink-0 items-center gap-2">{children}</div>}
      </div>
    </header>
  );
}

/** The one main action of a list: a round plus on a phone, with its name where there is room. */
export function AddButton({ label, href, onClick }: { label: string } & ({ href: string; onClick?: undefined } | { href?: undefined; onClick: () => void })) {
  const className = cn(PRIMARY_BUTTON, "max-sm:size-11 max-sm:px-0 [&_svg]:size-5");
  const content = (
    <>
      <Plus strokeWidth={2.5} aria-hidden="true" />
      <span className="max-sm:sr-only">{label}</span>
    </>
  );
  return href ? (
    <ButtonLink href={href} className={className}>
      {content}
    </ButtonLink>
  ) : (
    <Button onClick={onClick} className={className}>
      {content}
    </Button>
  );
}
