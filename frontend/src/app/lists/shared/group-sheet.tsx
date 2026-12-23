"use client";

import { useRef, useState, type FormEvent } from "react";
import { GripVertical, Plus, Trash2 } from "lucide-react";
import { LIST_NAME_MAX, normalizeLine } from "@backend/shared/lists";
import type { ListGroup, SList } from "@backend/types/lists";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { BottomSheet } from "@/components/motion/bottom-sheet";
import { useLists } from "../lists-context";
import { ReorderList } from "./reorder-list";
import { SchedulePicker } from "./schedule-picker";
import { iconButton } from "./list-theme";

interface Props {
  open: boolean;
  listId: string | null;
  onClose: () => void;
}

export function GroupSheet({ open, listId, onClose }: Props) {
  const { index } = useLists();
  const list = listId ? index.list(listId) : undefined;
  return (
    <BottomSheet open={open} onClose={onClose} label={t(`lists.groups.title.${list?.kind ?? "collection"}`)} centered>
      {list && <Body key={list.id} list={list} />}
    </BottomSheet>
  );
}

function GroupRow({ group, list }: { group: ListGroup; list: SList }) {
  const { actions } = useLists();
  const [name, setName] = useState(group.name);
  const [seen, setSeen] = useState(group.name);
  if (group.name !== seen) {
    setSeen(group.name);
    setName(group.name);
  }
  const commit = () => {
    const next = normalizeLine(name);
    if (!next) setName(group.name);
    else if (next !== group.name) actions.patch("groups", group.id, { name: next });
  };
  return (
    <div className="flex flex-col px-1">
      <div className="flex min-h-12 items-center gap-1">
        <GripVertical className="size-4 shrink-0 text-muted-foreground/60" aria-hidden="true" />
        <input
          value={name}
          maxLength={LIST_NAME_MAX}
          aria-label={t("lists.groups.name")}
          onChange={(e) => setName(e.target.value)}
          onBlur={commit}
          onKeyDown={(e) => e.key === "Enter" && e.currentTarget.blur()}
          className="min-h-11 min-w-0 flex-1 rounded-lg bg-transparent px-2 text-[15px] text-foreground outline-none focus-visible:bg-foreground/[0.06] focus-visible:outline-2 focus-visible:outline-brand"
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
      {list.kind === "checklist" && (
        <SchedulePicker value={group.schedule} onChange={(schedule) => actions.patch("groups", group.id, { schedule })} />
      )}
    </div>
  );
}

function Body({ list }: { list: SList }) {
  const { index, actions } = useLists();
  const [name, setName] = useState("");
  const [schedule, setSchedule] = useState<ListGroup["schedule"]>("always");
  const field = useRef<HTMLInputElement>(null);
  const groups = index.groupsOf(list.id);

  const add = (e: FormEvent) => {
    e.preventDefault();
    const clean = normalizeLine(name);
    if (!clean) return;
    actions.createGroup(list.id, { name: clean, schedule: list.kind === "checklist" ? schedule : "always" });
    setName("");
    field.current?.focus();
  };

  return (
    <div className="flex min-h-0 flex-col gap-3 overflow-y-auto overscroll-contain px-4 pb-5">
      <h2 className="px-1 font-display text-xl text-foreground">{t(`lists.groups.title.${list.kind}`)}</h2>
      <p className="px-1 text-sm text-pretty text-muted-foreground">{t(`lists.groups.hint.${list.kind}`)}</p>
      <form onSubmit={add} className="flex flex-col gap-1">
        <div className="flex items-center gap-1">
          <input
            ref={field}
            value={name}
            maxLength={LIST_NAME_MAX}
            placeholder={t(`lists.groups.placeholder.${list.kind}`)}
            aria-label={t(`lists.groups.placeholder.${list.kind}`)}
            enterKeyHint="enter"
            autoComplete="off"
            onChange={(e) => setName(e.target.value)}
            className="min-h-12 min-w-0 flex-1 rounded-xl bg-foreground/[0.06] px-3 text-base text-foreground outline-none placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-brand"
          />
          <button type="submit" disabled={!normalizeLine(name)} aria-label={t("lists.groups.add")} className={cn(iconButton, "bg-foreground/[0.06] text-foreground")}>
            <Plus className="size-5" aria-hidden="true" />
          </button>
        </div>
        {list.kind === "checklist" && <SchedulePicker value={schedule} onChange={setSchedule} />}
      </form>
      {groups.length === 0 ? (
        <p className="px-1 py-2 text-sm text-muted-foreground">{t(`lists.groups.empty.${list.kind}`)}</p>
      ) : (
        <ReorderList
          rows={groups}
          label={t(`lists.groups.title.${list.kind}`)}
          onMove={(id, move) => actions.move("groups", id, move)}
          className="shrink-0 overflow-hidden rounded-xl bg-foreground/[0.03] ring-1 ring-foreground/[0.06]"
          rowClassName="before:absolute before:inset-x-3 before:top-0 before:h-px before:bg-foreground/[0.06] first:before:hidden"
          render={(group) => <GroupRow group={group} list={list} />}
        />
      )}
    </div>
  );
}
