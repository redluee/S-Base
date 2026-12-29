import { newId } from "./ids";
import { isRecord, type OfflineStorage, readJson, removeKey, writeJson } from "./offline-storage";

export interface QueuedChange {
  key?: string;
  /** The keys of the older changes that this one contains. */
  merged?: string[];
}

export interface StoredQueue<Op> {
  ops: Op[];
  idMap: Record<string, number>;
}

const contains = ({ key, merged }: QueuedChange, wanted: string | undefined) =>
  wanted !== undefined && (key === wanted || merged?.includes(wanted) === true);

/**
 * The unsent changes on this device. Tabs share them: a tab only replaces its own changes and leaves those of
 * another tab in their place, so closing both loses nothing. A new tab takes over everything it finds.
 */
export function createOfflineQueue<Op extends QueuedChange>(storage: OfflineStorage | null, name: string) {
  const known = new Set<string>();
  const shared = new Set<string>();

  function read(): StoredQueue<Op> {
    const data = readJson(storage, name);
    if (!isRecord(data) || !Array.isArray(data.ops)) return { ops: [], idMap: {} };
    return { ops: data.ops as Op[], idMap: isRecord(data.idMap) ? (data.idMap as Record<string, number>) : {} };
  }

  /** A change that was in the storage and is gone from it was sent, or merged with a newer one, by another tab. */
  const isGone = ({ key }: Op, stored: Op[]) =>
    key !== undefined && shared.has(key) && !stored.some((op) => op.key === key);

  function share(ops: Op[]) {
    for (const { key } of ops) if (key) shared.add(key);
  }

  return {
    load(): StoredQueue<Op> {
      const { ops, idMap } = read();
      share(ops);
      const own = ops.map((op) => (op.key ? op : withKey(op)));
      for (const { key } of own) if (key) known.add(key);
      return { ops: own, idMap };
    },

    save(ops: Op[], idMap: Record<string, number> = {}): void {
      for (const { key } of ops) if (key) known.add(key);
      const stored = read();
      const own = ops.filter((op) => !isGone(op, stored.ops));
      const all = [...own];
      let place = 0;
      for (const op of stored.ops) {
        const mine = all.findIndex((other) => contains(other, op.key));
        if (mine >= 0) place = Math.max(place, mine + 1);
        else if (op.key !== undefined && !known.has(op.key)) all.splice(place++, 0, op);
      }
      if (all.length === 0) return removeKey(storage, name);
      if (writeJson(storage, name, { ops: all, idMap: { ...stored.idMap, ...idMap } })) share(own);
    },

    isSentElsewhere(op: Op): boolean {
      const { ops } = read();
      return isGone(op, ops) && !ops.some((other) => contains(other, op.key));
    },
  };
}

const MERGED_KEPT = 50;

/** The key of a change that takes the place of an older one. */
export function mergedKeys(older: QueuedChange, newer: QueuedChange): QueuedChange {
  const merged = [...(older.merged ?? []), ...(older.key ? [older.key] : [])].slice(-MERGED_KEPT);
  return { key: newer.key, ...(merged.length > 0 && { merged }) };
}

export const withKey = <Op extends QueuedChange>(op: Op): Op => ({ ...op, key: newId() });
