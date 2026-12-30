import { SearchX } from "lucide-react";
import type { ComponentType, ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { t } from "@/lib/lang";
import type { Hue } from "./hues";
import { IconTile } from "./icon-tile";
import { SECONDARY_BUTTON } from "./styles";

/** A page without records says what belongs there; a search without a match says how to get back. */
export function EmptyState({ icon, hue = "grey", title, text, children }: {
  icon: ComponentType<{ strokeWidth?: number }>;
  hue?: Hue;
  title: string;
  text?: string;
  children?: ReactNode;
}) {
  return (
    <div className="flex flex-col items-center px-4 py-12 text-center">
      <IconTile icon={icon} hue={hue} className="mb-5 size-20 animate-cf-pop rounded-full [&>svg]:size-8" />
      <h2 className="font-fin-display text-fin-stat text-fin-strong">{title}</h2>
      {text && <p className="mt-1 max-w-sm text-fin-body text-pretty text-fin-subtle">{text}</p>}
      {children && <div className="mt-5 flex flex-wrap justify-center gap-2">{children}</div>}
    </div>
  );
}

/** Nothing found. With only a search word there are no filters to clear, so then it does not speak of them. */
export function NoMatch({ onlySearched, onClearSearch, onClear }: {
  onlySearched: boolean;
  onClearSearch: () => void;
  onClear: () => void;
}) {
  return (
    <EmptyState icon={SearchX} title={t("cashflow.noMatchTitle")} text={t(onlySearched ? "cashflow.noMatchSearchText" : "cashflow.noMatchText")}>
      <Button variant="outline" onClick={onlySearched ? onClearSearch : onClear} className={SECONDARY_BUTTON}>
        {t(onlySearched ? "cashflow.clearSearch" : "Wis filters")}
      </Button>
    </EmptyState>
  );
}
