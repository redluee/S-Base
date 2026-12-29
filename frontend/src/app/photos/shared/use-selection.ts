"use client";

import { useCallback, useMemo, useRef, useState } from "react";
import { toggleSelection } from "./selection-range";

export interface PhotoSelection {
  ids: ReadonlySet<string>;
  count: number;
  active: boolean;
  has: (id: string) => boolean;
  toggle: (id: string, options?: { range?: boolean; order?: string[] }) => void;
  select: (ids: string[]) => void;
  clear: () => void;
}

export function useSelection(): PhotoSelection {
  const [ids, setIds] = useState<ReadonlySet<string>>(() => new Set());
  const anchor = useRef<string | null>(null);

  const toggle = useCallback<PhotoSelection["toggle"]>((id, options) => {
    const from = options?.range ? anchor.current : null;
    anchor.current = id;
    setIds((current) => toggleSelection(current, id, { anchor: from, order: options?.order }));
  }, []);
  const select = useCallback((next: string[]) => setIds(new Set(next)), []);
  const clear = useCallback(() => {
    anchor.current = null;
    setIds((current) => (current.size === 0 ? current : new Set()));
  }, []);

  return useMemo(
    () => ({ ids, count: ids.size, active: ids.size > 0, has: (id: string) => ids.has(id), toggle, select, clear }),
    [ids, toggle, select, clear],
  );
}
