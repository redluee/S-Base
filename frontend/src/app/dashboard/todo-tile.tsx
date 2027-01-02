"use client";

import { daysBetween, today } from "@backend/shared/dates";
import { todoColorHex } from "@backend/shared/todo";
import type { DashboardTask, DashboardTodo } from "@backend/types/dashboard";
import { Check, Flag } from "lucide-react";
import { type CSSProperties, type ReactNode, useState } from "react";
import { haptic } from "@/components/motion/haptics";
import { InlineAlert } from "@/components/ui/inline-alert";
import { api } from "@/lib/api";
import { t } from "@/lib/lang";
import { readableColor } from "@/lib/readable-color";
import { useActionError } from "@/lib/use-action-error";
import { cn } from "@/lib/utils";
import { plural } from "./signals";
import type { TileSize } from "./tile-layout";

/** Tasks that fit per tile size, on a phone and on a wider screen. */
const TASK_LIMITS = { large: [4, 5], wide: [1, 2] } as const;

const dueFormat = new Intl.DateTimeFormat("nl-NL", { day: "numeric", month: "short", timeZone: "UTC" });

function dueLabel(dueDate: string): { text: string; overdue: boolean } {
  const days = daysBetween(today(), dueDate);
  if (days === 0) return { text: t("dashboard.todo.today"), overdue: false };
  if (days === 1) return { text: t("dashboard.todo.tomorrow"), overdue: false };
  return { text: dueFormat.format(new Date(`${dueDate}T00:00:00Z`)), overdue: days < 0 };
}

/** The next tasks, to be checked off right here. A checked task stays visible until the next refresh, so it can be undone. */
export function TodoTile({ todo, size, header, action, onChanged }: { todo: DashboardTodo; size: TileSize; header: ReactNode; action: ReactNode; onChanged: () => void }) {
  const [done, setDone] = useState<ReadonlySet<number>>(new Set());
  const [busy, setBusy] = useState<ReadonlySet<number>>(new Set());
  const { error, report, clear } = useActionError();
  const mark = (id: number, value: boolean) =>
    setDone((current) => {
      const next = new Set(current);
      if (value) next.add(id);
      else next.delete(id);
      return next;
    });

  async function toggle(task: DashboardTask) {
    if (busy.has(task.id)) return;
    const completing = !done.has(task.id);
    clear();
    haptic("tick");
    mark(task.id, completing);
    setBusy((current) => new Set(current).add(task.id));
    try {
      await (completing ? api.todo.tasks.complete(task.id) : api.todo.tasks.uncomplete(task.id));
      onChanged();
    } catch (err) {
      mark(task.id, !completing);
      report(err, "dashboard.todo.failed");
    } finally {
      setBusy((current) => new Set([...current].filter((id) => id !== task.id)));
    }
  }

  const open = Math.max(0, todo.open - todo.tasks.filter((task) => done.has(task.id)).length);
  if (size === "small" || size === "compact") {
    return (
      <>
        <div className="flex items-center gap-1">
          <div className="min-w-0 flex-1">{header}</div>
          {action}
        </div>
        <div className="mt-auto min-w-0">
          <p className="text-lg leading-tight font-medium tracking-tight tabular-nums lg:text-2xl">
            {todo.open === 0 ? t("dashboard.todo.empty") : plural("dashboard.todo.count", todo.open)}
          </p>
          {todo.tasks[0] && <p className="mt-1 truncate text-xs text-muted-foreground lg:text-[0.8125rem]">{todo.tasks[0].title}</p>}
        </div>
      </>
    );
  }
  const [mobileLimit, desktopLimit] = TASK_LIMITS[size];
  return (
    <>
      <div className="flex items-center gap-3">
        <div className="min-w-0 flex-1">{header}</div>
        {todo.open > 0 && (
          <span className="shrink-0 text-xs text-muted-foreground tabular-nums lg:text-[0.8125rem]">
            {t("dashboard.todo.open", { count: String(open) })}
          </span>
        )}
        {action}
      </div>
      {error && <InlineAlert className="mt-2">{error}</InlineAlert>}
      {todo.tasks.length === 0 ? (
        <div className="mt-auto">
          <p className="text-2xl leading-tight lg:text-3xl font-medium tracking-tight">{t("dashboard.todo.empty")}</p>
          <p className="mt-1.5 text-[0.8125rem] text-muted-foreground">{t("dashboard.todo.emptyHint")}</p>
        </div>
      ) : (
        <ul className="mt-2 flex min-h-0 flex-1 flex-col justify-evenly lg:mt-3">
          {todo.tasks.slice(0, desktopLimit).map((task, index) => (
            <TaskRow key={task.id} task={task} done={done.has(task.id)} onToggle={() => toggle(task)} className={index >= mobileLimit ? "hidden lg:flex" : "flex"} />
          ))}
        </ul>
      )}
    </>
  );
}

function TaskRow({ task, done, onToggle, className }: { task: DashboardTask; done: boolean; onToggle: () => void; className: string }) {
  const due = task.dueDate ? dueLabel(task.dueDate) : null;
  return (
    <li className={cn("items-center gap-1", className)}>
      <button
        type="button"
        role="checkbox"
        aria-checked={done}
        aria-label={t(done ? "dashboard.todo.reopen" : "dashboard.todo.complete", { title: task.title })}
        onClick={onToggle}
        style={{ "--task-color": readableColor(todoColorHex(task.color)) } as CSSProperties}
        className="group/check pointer-events-auto -ml-2.5 flex size-11 shrink-0 cursor-pointer items-center justify-center rounded-full outline-none focus-visible:ring-2 focus-visible:ring-(--module-color)"
      >
        <span
          className={cn(
            "flex size-5.5 items-center justify-center rounded-full border-2 border-(--task-color) transition-[background-color,transform] duration-200",
            done ? "scale-105 bg-(--task-color)" : "group-hover/check:bg-(--task-color)/25",
          )}
        >
          <Check strokeWidth={3.5} aria-hidden="true" className={cn("size-3 text-zinc-950 transition-opacity", done ? "opacity-100" : "opacity-0")} />
        </span>
      </button>
      <span
        className={cn(
          "min-w-0 flex-1 truncate text-[0.9375rem] transition-colors duration-300",
          done && "text-muted-foreground line-through",
        )}
      >
        {task.title}
      </span>
      {task.flagged && !done && <Flag className="size-3.5 shrink-0 fill-amber-400 text-amber-400" role="img" aria-label={t("dashboard.todo.flagged")} />}
      {due && !done && (
        <span className={cn("ml-2 shrink-0 text-xs tabular-nums", due.overdue ? "font-medium text-destructive" : "text-muted-foreground")}>{due.text}</span>
      )}
    </li>
  );
}
