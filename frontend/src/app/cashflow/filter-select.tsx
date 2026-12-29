import { ArrowUpDown, ChevronDown, type LucideIcon } from "lucide-react";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Field, SelectInput } from "./field";
import { FOCUS, PRESS } from "./styles";

interface Option {
  value: string;
  label: string;
  /** The heading it is under. Options of one group stand together. */
  group?: string;
}

/** One filter of a list, or its order. On a phone a field in a sheet, on a desktop a pill next to the search field. */
export interface FilterChoice {
  icon: LucideIcon;
  label: string;
  value: string;
  options: Option[];
  onChange: (value: string) => void;
  /** Says what was chosen, once that is not the usual. */
  chip?: string;
  /** Back to the usual. */
  onClear: () => void;
}

function Options({ options }: { options: Option[] }) {
  const groups = [...new Set(options.map((option) => option.group))];
  return groups.map((group) => {
    const own = options
      .filter((option) => option.group === group)
      .map(({ value, label }) => (
        <option key={value} value={value}>
          {label}
        </option>
      ));
    return group ? (
      <optgroup key={group} label={group}>
        {own}
      </optgroup>
    ) : (
      own
    );
  });
}

export function FilterField({ choice: { label, value, options, onChange } }: { choice: FilterChoice }) {
  return (
    <Field label={label}>
      <SelectInput value={value} onChange={(event) => onChange(event.target.value)}>
        <Options options={options} />
      </SelectInput>
    </Field>
  );
}

const PILL =
  "h-11 w-full cursor-pointer appearance-none truncate rounded-full pr-9 pl-9.5 text-base font-semibold lg:text-sm field-sizing-content [&_option]:bg-fin-sheet [&_option]:text-fin-fg [&_optgroup]:bg-fin-sheet";

export function FilterPill({ choice: { icon: Icon, label, value, options, onChange, chip } }: { choice: FilterChoice }) {
  return (
    <span className={cn("relative block max-w-56 shrink-0", chip ? "text-fin-bg" : "text-fin-fg")}>
      <Icon className="pointer-events-none absolute top-1/2 left-3.5 z-10 size-4 -translate-y-1/2 opacity-70" aria-hidden="true" />
      <select
        aria-label={label}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        className={cn(PILL, chip ? "bg-fin-fg" : "bg-fin-surface hover:bg-fin-raised", PRESS, FOCUS)}
      >
        <Options options={options} />
      </select>
      <ChevronDown className="pointer-events-none absolute top-1/2 right-3.5 size-4 -translate-y-1/2 opacity-70" aria-hidden="true" />
    </span>
  );
}

/** The order of a list, for `choices` or as a pill of its own. The first option is the usual order. */
export function sortChoice(value: string, options: Option[], onChange: (value: string) => void): FilterChoice {
  const [usual] = options;
  return {
    icon: ArrowUpDown,
    label: t("Sorteer op"),
    value,
    options,
    onChange,
    chip: value === usual.value ? undefined : options.find((option) => option.value === value)?.label,
    onClear: () => onChange(usual.value),
  };
}
