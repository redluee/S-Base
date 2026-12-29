const WAIT_MS = 10_000;

/**
 * Lets one tab at a time do this work, so two tabs do not send the same changes through each other. A tab that
 * the phone put to sleep may keep its turn: after a while this one goes on without waiting.
 */
export async function oneTabAtATime<T>(name: string, work: () => Promise<T>, waitMs = WAIT_MS): Promise<T> {
  const locks = typeof navigator === "undefined" ? undefined : navigator.locks;
  if (!locks) return work();
  let started = false;
  try {
    return await locks.request(name, { signal: AbortSignal.timeout(waitMs) }, () => {
      started = true;
      return work();
    });
  } catch (err) {
    if (started) throw err;
    return work();
  }
}
