import { Plus } from "lucide-react";
import type { ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { ButtonLink } from "@/components/ui/button-link";
import { cn } from "@/lib/utils";
import { BackLink } from "./back-link";
import type { Look } from "./hues";
import { IconTile } from "./icon-tile";
import { PRIMARY_BUTTON } from "./styles";

/** Where the focus goes when what had it is gone: see `catchFocus`. */
export const pageTitle = () => document.querySelector<HTMLElement>("main h1");

/** The title of a page with, on the same line, what can be done there: at most one `AddButton` or two round buttons. */
export function PageHeader({ title, look, subtitle, back, middle, children }: {
  title: string;
  /** The icon and the colour of this part of cashflow, the same as in the navigation. Next to the sidebar it would be there twice. */
  look?: Look;
  /** One short line, such as the status of an invoice. */
  subtitle?: ReactNode;
  back?: { href: string; label: string };
  /** What the whole page is about, such as its year: a line of its own on a phone. */
  middle?: ReactNode;
  children?: ReactNode;
}) {
  return (
    <header className="flex flex-col gap-1">
      {back && <BackLink {...back} />}
      <div className={cn("flex gap-3", subtitle ? "items-start" : "items-center", Boolean(middle) && "flex-wrap")}>
        {look && <IconTile {...look} size="lg" className="-my-0.5 animate-cf-pop max-[22.5rem]:hidden lg:hidden" />}
        <div className="min-w-0 flex-1">
          <h1 tabIndex={-1} className="font-fin-display text-fin-title text-balance text-fin-strong outline-none wrap-anywhere">
            {title}
          </h1>
          {subtitle && <div className="mt-1.5 text-sm font-medium text-fin-muted wrap-anywhere">{subtitle}</div>}
        </div>
        {middle && <div className="max-sm:order-last max-sm:basis-full">{middle}</div>}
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
