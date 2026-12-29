/** React key for a form: it starts over when the page brings different data, and keeps its input when nothing changed. */
export function dataKey(data: unknown): string {
  return JSON.stringify(data ?? null);
}
