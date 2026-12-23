"use client";

import { forwardRef, useState } from "react";
import { Check, GripVertical, Plus, Trash2 } from "lucide-react";
import { LIST_NAME_MAX, normalizeLine } from "@backend/shared/lists";
import type { SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { ItemRow } from "../shared/item-row";
import { iconButton, pillButton, surface } from "../shared/list-theme";
import { ReorderList } from "../shared/reorder-list";
import { SchedulePicker, scheduleLabel } from "../shared/schedule-picker";
import type { SectionModel } from "./checklist-model";

interface Props {
  section: SectionModel;
  list: SList;
  color: string;
  edit: boolean;
  titled: boolean;
}

function GroupName({ section }: { section: SectionModel }) {
  const { actions } = useLists();
  const group = section.group;
  const [name, setName] = useState(group?.name ?? "");
  const [seen, setSeen] = useState(group?.name ?? "");
  if (group && group.name !== seen) {
    setSeen(group.name);
    setName(group.name);
  }
  if (!group) return <h2 className="min-h-11 px-2 py-3 text-sm font-medium text-muted-foreground">{t("lists.checklist.loose")}</h2>;
  const commit = () => {
    const next = normalizeLine(name);
    if (!next) setName(group.name);
    else if (next !== group.name) actions.patch("groups", group.id, { name: next });
  };
  return (
    <div className="flex items-center gap-1">
      <input
        value={name}
        maxLength={LIST_NAME_MAX}
        aria-label={t("lists.groups.name")}
        onChange={(e) => setName(e.target.value)}
        onBlur={commit}
        onKeyDown={(e) => e.key === "Enter" && e.currentTarget.blur()}
        className="min-h-11 min-w-0 flex-1 rounded-lg bg-transparent px-2 text-[15px] font-medium text-foreground outline-none focus-visible:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
      />
      <button
        type="button"
        className={cn(iconButton, "hover:text-red-400")}
        aria-label={t("lists.groups.delete", { name: group.name })}
        onClick={() => actions.remove("groups", group.id)}
      >
        <Trash2 className="size-4" aria-hidden="true" />
      </button>
    </div>
  );
}

export const SectionBlock = forwardRef<HTMLSpanElement, Props>(function SectionBlock({ section, list, color, edit, titled }, wave) {
  const { actions } = useLists();
  const ui = useListsUi();
  const group = section.group;
  const heading = group?.name ?? t("lists.checklist.loose");
  const interactive = section.due && !edit;

  const row = (r: SectionModel["rows"][number]) => (
    <ItemRow
      title={r.item.title}
      color={color}
      mode="toggle"
      checked={r.checked}
      checkable={interactive}
      leading={
        edit ? (
          <GripVertical className="ml-2 size-4 shrink-0 text-muted-foreground/60" aria-hidden="true" />
        ) : interactive ? undefined : (
          <span className="w-5 shrink-0" aria-hidden="true" />
        )
      }
      onOpen={(origin) => ui.openItem(r.item.id, origin)}
      onComplete={interactive ? () => actions.toggleCheck(list.id, r.item.id) : undefined}
      onDelete={edit ? () => actions.remove("items", r.item.id) : undefined}
    >
      <span className={cn("text-[15px] leading-snug text-pretty", r.checked && interactive ? "text-muted-foreground line-through decoration-foreground/30" : "text-foreground")}>
        {r.item.title}
      </span>
      {r.item.note.trim() && <span className="line-clamp-1 text-xs text-muted-foreground">{r.item.note.trim().split("\n")[0]}</span>}
    </ItemRow>
  );

  return (
    <section aria-label={heading} className={cn("relative overflow-hidden", surface)}>
      <span ref={wave} aria-hidden="true" className="pointer-events-none absolute inset-0 z-10 origin-left opacity-0" style={{ backgroundColor: color }} />
      {(titled || edit) && (
        <div className="px-3 pt-1">
          {edit ? (
            <GroupName section={section} />
          ) : (
            <div className="flex min-h-11 items-center gap-2 px-1">
              <h2 className="min-w-0 truncate text-[15px] font-medium text-foreground">{heading}</h2>
              {group && group.schedule !== "always" && scheduleLabel(group.schedule) !== heading && (
                <span className="shrink-0 rounded-full bg-foreground/[0.06] px-2 py-0.5 text-[11px] text-muted-foreground">{scheduleLabel(group.schedule)}</span>
              )}
              <span className="ml-auto flex shrink-0 items-center gap-1.5 text-xs text-muted-foreground tabular-nums">
                {section.complete && section.due ? <Check className="size-4" style={{ color }} strokeWidth={3} aria-hidden="true" /> : null}
                {section.due && `${section.done}/${section.total}`}
              </span>
            </div>
          )}
          {edit && group && (
            <div className="px-1">
              <SchedulePicker value={group.schedule} onChange={(schedule) => actions.patch("groups", group.id, { schedule })} />
            </div>
          )}
        </div>
      )}
      {edit ? (
        <ReorderList
          rows={section.rows.map((r) => ({ ...r, id: r.item.id }))}
          label={heading}
          onMove={(id, move) => actions.move("items", id, move)}
          rowClassName="before:absolute before:inset-x-3 before:top-0 before:h-px before:bg-foreground/[0.06] first:before:hidden"
          render={row}
        />
      ) : (
        <ul>
          {section.rows.map((r) => (
            <li key={r.item.id} className="relative before:absolute before:inset-x-3 before:top-0 before:z-10 before:h-px before:bg-foreground/[0.06] first:before:hidden">
              {row(r)}
            </li>
          ))}
        </ul>
      )}
      {edit && (
        <div className="px-3 pb-3 pt-1">
          <button
            type="button"
            className={pillButton}
            onClick={() => ui.openQuickAdd({ listId: list.id, groupId: group?.id ?? null })}
          >
            <Plus className="size-4" aria-hidden="true" />
            {t("lists.checklist.addTo", { name: heading })}
          </button>
        </div>
      )}
    </section>
  );
});
