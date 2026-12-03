import { subtaskCounter, TODO_SUBTASK_MAX } from "@backend/shared/todo";
import { cn } from "@/lib/utils";

export function SubtaskCounter({ length }: { length: number }) {
  const label = subtaskCounter(length);
  if (!label) return null;
  return (
    <span
      aria-hidden="true"
      className={cn(
        "relative flex h-11 shrink-0 items-center self-end text-xs tabular-nums transition-colors duration-150",
        length >= TODO_SUBTASK_MAX ? "text-destructive" : "text-muted-foreground",
      )}
    >
      {label}
    </span>
  );
}
