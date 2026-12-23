import { checkDay } from "@backend/shared/lists";
import { newId } from "./engine/ids";
import { buildIndex } from "./engine/selectors";
import { put, type ActionContext } from "./actions-write";
import type { ListsActions } from "./store-types";

type RunActions = Pick<
  ListsActions,
  "startRun" | "finishRun" | "reopenRun" | "newRun" | "toggleCheck" | "check"
>;

export function createRunActions(ctx: ActionContext): RunActions {
  const index = () => buildIndex(ctx.data());

  const startRun: RunActions["startRun"] = (listId, title = null) => {
    const open = index().openRun(listId);
    if (open) return open;
    const id = newId();
    ctx.commit([put("runs", id, { listId, title })]);
    const created = index().run(id);
    if (!created) throw new Error("lists: run missing right after create");
    return created;
  };

  const check: RunActions["check"] = (runId, itemId, day, checked) =>
    ctx.commit([{ entity: "runs", id: runId, kind: "check", body: { itemId, day, checked } }]);

  const finishRun: RunActions["finishRun"] = (runId) => {
    if (!index().run(runId)) return;
    ctx.commit([put("runs", runId, { finished: true })]);
    ctx.pushUndo({ kind: "finish", key: `finish:${runId}`, runId });
  };

  return {
    startRun,
    finishRun,
    check,
    reopenRun: (runId) => ctx.commit([put("runs", runId, { finished: false })]),
    newRun: (listId, title = null) => {
      const open = index().openRun(listId);
      const id = newId();
      const ops = [
        ...(open ? [put("runs", open.id, { finished: true })] : []),
        put("runs", id, { listId, title }),
      ];
      ctx.commit(ops);
      const created = index().run(id);
      if (!created) throw new Error("lists: run missing right after create");
      return created;
    },
    toggleCheck: (listId, itemId, checked) => {
      const ix = index();
      const item = ix.item(itemId);
      if (!item) return;
      const schedule = (item.groupId && ix.group(item.groupId)?.schedule) || "always";
      const day = checkDay(schedule);
      const run = ix.openRun(listId) ?? startRun(listId);
      const on = checked ?? !run.checks.some((c) => c.itemId === itemId && c.day === day);
      check(run.id, itemId, day, on);
    },
  };
}
