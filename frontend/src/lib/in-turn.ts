/** Runs work that concerns the same id one after the other; work on other ids does not wait. */
export function createTurns() {
  const last = new Map<number, Promise<unknown>>();

  return function inTurn<T>(ids: number[], work: () => Promise<T>): Promise<T> {
    const before = ids.flatMap((id) => last.get(id) ?? []);
    const mine = before.length === 0 ? work() : Promise.allSettled(before).then(work);
    for (const id of ids) last.set(id, mine);
    const forget = () => {
      for (const id of ids) if (last.get(id) === mine) last.delete(id);
    };
    mine.then(forget, forget);
    return mine;
  };
}
