import { newId } from "./ids";
import { isRecord, type OfflineStorage, readJson, removeKey, writeJson } from "./offline-storage";

export interface QueuedChange {
  key?: string;
}

export interface StoredQueue<Op> {
  ops: Op[];
  idMap: Record<string, number>;
}

/**
 * The unsent changes on this device. Tabs share them: a tab only replaces its own changes and leaves those of
 * another tab in place, so closing both loses nothing. A new tab takes over everything it finds.
 */
export function createOfflineQueue<Op extends QueuedChange>(storage: OfflineStorage | null, name: string) {
  const known = new Set<string>();
  const inherited = new Set<string>();

  function read(): StoredQueue<Op> {
    const data = readJson(storage, name);
    if (!isRecord(data) || !Array.isArray(data.ops)) return { ops: [], idMap: {} };
    return { ops: data.ops as Op[], idMap: isRecord(data.idMap) ? (data.idMap as Record<string, number>) : {} };
  }

  return {
    load(): StoredQueue<Op> {
      const { ops, idMap } = read();
      for (const { key } of ops) if (key) inherited.add(key);
      const own = ops.map((op) => (op.key ? op : withKey(op)));
      for (const { key } of own) if (key) known.add(key);
      return { ops: own, idMap };
    },

    save(ops: Op[], idMap: Record<string, number> = {}): void {
      for (const { key } of ops) if (key) known.add(key);
      const stored = read();
      const others = stored.ops.filter(({ key }) => key !== undefined && !known.has(key));
      if (others.length + ops.length === 0) return removeKey(storage, name);
      writeJson(storage, name, { ops: [...others, ...ops], idMap: { ...stored.idMap, ...idMap } });
    },

    /** A change taken over from another tab that is gone from the storage was sent by that tab. */
    isSentElsewhere({ key }: Op): boolean {
      return key !== undefined && inherited.has(key) && !read().ops.some((op) => op.key === key);
    },
  };
}

export const withKey = <Op extends QueuedChange>(op: Op): Op => ({ ...op, key: newId() });
