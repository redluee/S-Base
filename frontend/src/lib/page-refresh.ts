let writing = 0;
let writes = 0;
let readFrom: number | null = null;

/** Every change that is sent to the server goes through here, so data that was read before it can be recognised. */
export async function asWrite<T>(work: () => Promise<T>): Promise<T> {
  writing += 1;
  writes += 1;
  try {
    return await work();
  } finally {
    writing -= 1;
    writes += 1;
  }
}

/** The page is being read from the server again. */
export function beginPageRefresh(): void {
  readFrom = writes;
}

/** Whether something was changed while the page was being read, so what comes in may still be the old state. */
export function isPageRefreshOutdated(): boolean {
  return readFrom !== null && (writing > 0 || writes !== readFrom);
}

/** The refresh is done. Returns whether it has to be done again. */
export function endPageRefresh(): boolean {
  const outdated = isPageRefreshOutdated();
  readFrom = null;
  return outdated;
}
