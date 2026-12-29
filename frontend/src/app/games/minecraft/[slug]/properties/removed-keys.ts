export function withRemovedKeys(props: Record<string, string>, removed: string[]): Record<string, string | null> {
  return { ...Object.fromEntries(removed.map((key) => [key, null])), ...props };
}
