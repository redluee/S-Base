import { SearchX } from "lucide-react";
import type { ComponentType, ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { t } from "@/lib/lang";
import { SECONDARY_BUTTON } from "./styles";

/** A page without records says what belongs there; a search without a match says how to get back. */
export function EmptyState({ icon: Icon, title, text, children }: {
  icon: ComponentType<{ className?: string }>;
  title: string;
  text?: string;
  children?: ReactNode;
}) {
  return (
    <div className="flex flex-col items-center px-4 py-12 text-center">
      <span className="mb-5 flex size-16 items-center justify-center rounded-full border-2 border-fin-line text-fin-muted" aria-hidden="true">
        <Icon className="size-6" />
      </span>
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
