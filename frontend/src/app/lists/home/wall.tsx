"use client";

import { useMemo } from "react";
import { today } from "@backend/shared/dates";
import { useLists } from "../lists-context";
import { useListsUi } from "../lists-ui";
import { tilePreview } from "../engine/previews";
import { distribute, useColumns } from "./use-columns";
import { Tile } from "./tile";
import { useGridReorder } from "./use-grid-reorder";

export function Wall() {
  const { index, actions } = useLists();
  const ui = useListsUi();
  const columns = useColumns();
  const ids = useMemo(() => index.lists.map((list) => list.id), [index]);
  const reorder = useGridReorder(ids, (id, move) => actions.move("lists", id, move));
  const day = today();
  const previews = useMemo(() => {
    const now = new Date(`${day}T12:00:00Z`);
    return new Map(index.lists.map((list) => [list.id, tilePreview(index, list, now)]));
  }, [index, day]);
  const cols = distribute(index.lists, columns);

  return (
    <div className="flex items-start gap-3" role="list">
      {cols.map((column, c) => (
        <div key={c} className="flex min-w-0 flex-1 flex-col gap-3">
          {column.map((list) => {
            const { dragging, dropTarget, ...props } = reorder.tileProps(list.id);
            const preview = previews.get(list.id);
            return (
              <div key={list.id} role="listitem">
                {preview && (
                  <Tile
                    list={list}
                    preview={preview}
                    dragging={dragging}
                    dropTarget={dropTarget}
                    onOpen={(origin) => ui.openList(list.id, origin)}
                    {...props}
                  />
                )}
              </div>
            );
          })}
        </div>
      ))}
    </div>
  );
}
