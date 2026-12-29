interface WaitOptions {
  isUp: () => Promise<boolean>;
  everyMs: number;
  onDown: () => void;
  /** Called once. `wasDown` is false when the very first check already got an answer. */
  onUp: (wasDown: boolean) => void;
}

/** Asks until there is an answer. Returns the function that stops it. */
export function waitUntilBack({ isUp, everyMs, onDown, onUp }: WaitOptions): () => void {
  let stopped = false;
  let timer: ReturnType<typeof setTimeout> | undefined;
  const check = async (wasDown: boolean) => {
    const up = await isUp();
    if (stopped) return;
    if (up) {
      onUp(wasDown);
      return;
    }
    if (!wasDown) onDown();
    timer = setTimeout(() => void check(true), everyMs);
  };
  void check(false);
  return () => {
    stopped = true;
    clearTimeout(timer);
  };
}
